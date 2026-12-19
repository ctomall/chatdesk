package com.ctomall.chatdesk

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun BridgeCard(onOpenLink: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val state = manager.state
    val label = when (state.phase) {
        "idle" -> "尚未启动"
        "starting", "connecting" -> "正在连接"
        "qr" -> "等待扫码"
        "requestingCode" -> "正在请求配对码"
        "pairCode" -> "等待配对码"
        "connected" -> "已连接"
        "disconnected" -> "已断开"
        "logged_out" -> "已退出登录"
        "error" -> "连接失败"
        else -> state.phase
    }
    DsCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DsChip("ChatDesk Bridge · whatsapp-rust", background = dsColors.accentSoft, foreground = dsColors.accentInk)
            Text("连接 WhatsApp", fontSize = 20.sp, color = dsColors.text)
            Text(
                "使用 ChatDesk 自有 Rust 协议桥（基于公开 whatsapp-rust）：二维码或手机号配对码连接，状态来自自有事件信封。已支持文本、媒体、位置、联系人名片、投票与已读/播放回执；入口见工具 → 功能与用法。",
                color = dsColors.text2, fontSize = 13.sp, lineHeight = 19.sp
            )
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text(label, color = dsColors.text, fontSize = 15.sp)
                if (state.phase == "connected") {
                    Spacer(Modifier.width(8.dp))
                    DsChip("已登录", background = dsColors.accentSoft, foreground = dsColors.accentInk)
                }
            }
            if (state.message.isNotBlank() && state.phase != "idle") {
                Text(state.message, color = if (state.phase == "error") dsColors.danger else dsColors.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
            }
            DsButton(
                if (state.phase == "connected") "查看连接状态" else "连接或绑定 WhatsApp",
                onOpenLink, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "link"
            )
            Text("非官方客户端，可能违反 WhatsApp 服务条款并带来账号限流或受限风险。仅绑定本人账号。whatsapp-rust 为 MIT 开源库，ChatDesk 自有桥代码与事件契约位于本项目。", fontSize = 11.5.sp, lineHeight = 17.sp, color = dsColors.text3)
        }
    }
}
