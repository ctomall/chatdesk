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
    val manager = remember(context) { WuppBridgeManager.get(context.applicationContext) }
    val state = manager.state
    val label = when (state.phase) {
        "idle" -> "尚未连接"
        "starting" -> "正在连接"
        "qr" -> "等待扫码"
        "requestingCode" -> "正在请求配对码"
        "pairCode" -> "等待配对码"
        "paired" -> "正在完成登录"
        "connected" -> "已连接"
        "expired" -> "二维码已过期"
        "disconnected" -> "已断开"
        "loggedOut" -> "已退出登录"
        "error" -> "连接失败"
        else -> state.phase
    }
    DsCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DsChip("Wupp v1.1.2 · MIT", background = dsColors.accentSoft, foreground = dsColors.accentInk)
            Text("连接 WhatsApp", fontSize = 20.sp, color = dsColors.text)
            Text(
                "使用 Wupp v1.1.2 的真实 Rust 协议桥：生成二维码或手机号配对码，连接状态来自原生事件。会话与密钥保存在本机，不是离线演示。",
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
                onOpenLink,
                Modifier.fillMaxWidth(),
                kind = ButtonKind.Primary,
                icon = "link"
            )
            Text("非官方客户端，可能违反 WhatsApp 服务条款并带来账号受限风险。仅绑定本人账号。MIT · Copyright © 2026 Wupp Contributors", fontSize = 11.5.sp, lineHeight = 17.sp, color = dsColors.text3)
        }
    }
}
