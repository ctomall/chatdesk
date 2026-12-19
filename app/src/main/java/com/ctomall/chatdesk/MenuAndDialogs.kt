package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

private data class MenuRow(
    val icon: String,
    val title: String,
    val trailing: String? = null,
    val danger: Boolean = false,
    val action: () -> Unit
)

@Composable
fun MenuLayer(store: ChatDeskStore) {
    val m = store.menu ?: return
    val c = dsColors
    val clipboard = LocalClipboardManager.current
    val chat = m.chatId?.let { store.chat(it) }

    val rows: List<MenuRow> = when (m.kind) {
        MenuKind.ChatList -> listOf(
            MenuRow("doublecheck", "本机记录全部标为已读") { store.markAllRead() },
            MenuRow("megaphone", "新建推广") { store.navigate(Screen.Feature("promo")) },
            MenuRow("list", "新建列表") { store.navigate(Screen.SettingsDetail("lists")) },
            MenuRow("settings", "设置") { store.navigate(Screen.Settings) },
            MenuRow("info", "关于 ChatDesk") { store.navigate(Screen.About) }
        )
        MenuKind.Calls -> listOf(
            MenuRow("check", "选择通话") { store.showToast("请长按或逐条选择拨号记录") },
            MenuRow("delete", "清除通话记录", danger = true) { store.openDialog(DialogKind.ClearCalls) },
            MenuRow("settings", "通话设置") { store.showToast("通话由系统拨号器处理") }
        )
        MenuKind.Tools -> listOf(
            MenuRow("info", "功能与用法") { store.navigate(Screen.Feature("bridgeGuide")) },
            MenuRow("bolt", "管理快速回复") { store.navigate(Screen.Feature("quickReplies")) },
            MenuRow("megaphone", "管理推广") { store.navigate(Screen.Feature("promo")) },
            MenuRow("settings", "账户与设置") { store.navigate(Screen.Settings) },
            MenuRow("refresh", "在线更新") { store.navigate(Screen.Update) },
            MenuRow("shield", "隐私与安全") { store.showToast("数据仅保存在本机") }
        )
        MenuKind.Chat -> buildList {
            chat?.let { ch ->
                add(MenuRow("person", "查看联系人资料") { store.openContact(ch.id) })
                add(MenuRow("search", "搜索聊天") { store.openSheet(SheetKind.ChatSearch, ch.id) })
                add(MenuRow(if (ch.muted) "bell" else "bell-off", if (ch.muted) "取消静音" else "静音通知") { store.toggleMute(ch.id) })
                add(MenuRow("lock", "聊天锁定") { store.toggleLock(ch.id) })
                add(MenuRow("doc", "复制聊天记录") {
                    clipboard.setText(AnnotatedString(store.messages(ch.id).joinToString("\n") { it.text }))
                    store.showToast("本机记录已复制")
                })
                add(MenuRow("delete", "清空聊天", danger = true) { store.clearChat(ch.id) })
                if (ch.blocked) add(MenuRow("block", "解除拉黑") { store.unblockChat(ch.id) })
                else add(MenuRow("block", "拉黑", danger = true) { store.openDialog(DialogKind.Block, ch.id) })
                add(MenuRow("flag", "举报", danger = true) { store.openDialog(DialogKind.Report, ch.id) })
            }
        }
        MenuKind.Contact -> buildList {
            chat?.let { ch ->
                add(MenuRow("share", "分享联系人") {
                    val summary = ch.name + (ch.phone?.let { " · $it" } ?: "")
                    clipboard.setText(AnnotatedString(summary))
                    store.showToast("联系人信息已复制")
                })
                add(MenuRow("search", "搜索聊天") { store.openSheet(SheetKind.ChatSearch, ch.id) })
                add(MenuRow(if (ch.muted) "bell" else "bell-off", if (ch.muted) "取消静音" else "静音通知") { store.toggleMute(ch.id) })
                add(MenuRow("list", "添加到列表") { store.showToast("列表整理尚未连接服务") })
                if (ch.blocked) add(MenuRow("block", "解除拉黑") { store.unblockChat(ch.id) })
                else add(MenuRow("block", "拉黑", danger = true) { store.openDialog(DialogKind.Block, ch.id) })
                add(MenuRow("flag", "举报", danger = true) { store.openDialog(DialogKind.Report, ch.id) })
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.matchParentSize()
                .background(Color.Black.copy(alpha = if (c.isDark) .42f else .14f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { store.dismissTransientOverlays() }
                )
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 10.dp)
                .width(300.dp)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(20.dp),
            color = c.menu,
            contentColor = c.text,
            shadowElevation = 14.dp,
            tonalElevation = 0.dp
        ) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 6.dp)
            ) {
                if (rows.isEmpty()) {
                    Text("没有可用选项", color = c.text2, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                }
                rows.forEach { row ->
                    Row(
                        Modifier.fillMaxWidth()
                            .pressClickable(scaleDown = 0.985f, onClick = {
                                store.dismissTransientOverlays()
                                row.action()
                            })
                            .padding(horizontal = 15.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(row.icon, size = 21.dp, tint = if (row.danger) c.danger else c.text2)
                        Spacer(Modifier.width(13.dp))
                        Text(
                            row.title, color = if (row.danger) c.danger else c.text,
                            fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)
                        )
                        if (row.trailing != null) {
                            Text(row.trailing, color = c.text3, fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DsDialog(
    title: String,
    body: String,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String?,
    onDismiss: () -> Unit,
    danger: Boolean = false
) {
    val c = dsColors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().padding(horizontal = 23.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth().shadow(18.dp, RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                color = c.surfaceElev,
                contentColor = c.text,
                tonalElevation = 0.dp
            ) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 21.dp, bottom = 13.dp)) {
                    if (danger) {
                        Box(
                            Modifier.size(40.dp).background(c.dangerSoft, RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) { AppIcon("warning", size = 23.dp, tint = c.danger) }
                        Spacer(Modifier.height(12.dp))
                    }
                    Text(title, color = c.text, fontSize = 19.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(body, color = c.text2, fontSize = 14.sp, lineHeight = 22.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (dismissText != null) {
                            DsTextButton(dismissText, onDismiss, color = c.text2)
                            Spacer(Modifier.width(4.dp))
                        }
                        DsButton(confirmText, onConfirm, kind = if (danger) ButtonKind.Danger else ButtonKind.Primary, small = true)
                    }
                }
            }
        }
    }
}

@Composable
fun DialogLayer(store: ChatDeskStore) {
    val d = store.dialog ?: return
    val chat = d.chatId?.let { store.chat(it) }
    val close = { store.dialog = null }
    when (d.kind) {
        DialogKind.Risk -> DsDialog(
            title = "这是一条高风险的可疑消息",
            body = "请留意以“账号异常、限制功能”等理由要求立即验证身份的消息。\n\n请勿点击不明链接，也不要提供验证码、密码或付款信息。若已经提供信息，请立即通过官方渠道联系平台并修改密码。\n\n本应用没有打开或验证任何外部链接。",
            confirmText = "我知道了", onConfirm = close, dismissText = null, onDismiss = close
        )
        DialogKind.Block -> {
            val blocked = chat?.blocked == true
            DsDialog(
                title = if (blocked) "解除本机拉黑 ${chat?.name.orEmpty()}？" else "在本机拉黑 ${chat?.name.orEmpty()}？",
                body = if (blocked) "解除后可以继续在这个会话保存本机记录。该标记只保存在本机。"
                else "标记后这个会话的输入区会显示为已拉黑，不能继续保存记录。该标记只保存在本机，不会通知对方或平台。",
                confirmText = if (blocked) "解除拉黑" else "拉黑",
                onConfirm = {
                    close()
                    chat?.let { if (blocked) store.unblockChat(it.id) else store.blockChat(it.id) }
                },
                dismissText = "取消", onDismiss = close, danger = !blocked
            )
        }
        DialogKind.Report -> DsDialog(
            title = "举报 ${chat?.name.orEmpty()}？",
            body = "确认后只会在本机将此会话标记为已举报。不会向任何平台发送报告，也不会联系对方。",
            confirmText = "提交举报",
            onConfirm = { close(); chat?.let { store.reportChat(it.id) } },
            dismissText = "取消", onDismiss = close, danger = true
        )
        DialogKind.ClearCalls -> DsDialog(
            title = "清除通话记录？",
            body = "会删除这台设备上的全部拨号请求记录。此操作不可撤销。它不会删除系统拨号器中的记录。",
            confirmText = "清除", onConfirm = { close(); store.clearCalls() },
            dismissText = "取消", onDismiss = close, danger = true
        )
        DialogKind.MetricInfo -> DsDialog(
            title = "本机概览说明",
            body = "这三项分别统计保存在这台设备上的会话数、文字记录数和近况数，不包含已清除的数据，也不代表网络或业务指标。\n\n数据不会上传到任何分析服务。",
            confirmText = "知道了", onConfirm = close, dismissText = null, onDismiss = close
        )
        DialogKind.ClearData -> DsDialog(
            title = "清除全部本机数据？",
            body = "会删除本机的联系人、聊天记录、拨号记录、近况、常用语、推广文案和设置，恢复到空白状态。此操作不可撤销。",
            confirmText = "清除数据", onConfirm = { close(); store.resetDemoData() },
            dismissText = "取消", onDismiss = close, danger = true
        )
    }
}
