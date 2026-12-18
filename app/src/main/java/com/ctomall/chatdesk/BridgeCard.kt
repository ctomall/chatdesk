package com.ctomall.chatdesk

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun BridgeCard() {
    var result by remember { mutableStateOf("尚未加载") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    DsCard(Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DsChip("离线测试", background = dsColors.accentSoft, foreground = dsColors.accentInk)
            Text("Wupp · WhatsApp Rust 桥", fontSize = 20.sp, color = dsColors.text)
            Text("v1.1.2 · 此检查只在本机运行，不登录、不联网，不读取其他应用的数据。", color = dsColors.text2)
            Text(result, color = dsColors.text)
            DsButton(if (busy) "检查中…" else "检查原生桥", {
                busy = true
                scope.launch {
                    try {
                        result = withContext(Dispatchers.IO) {
                            try {
                                val status = com.wa.bridge.whatsbridge.Whatsbridge.probe()
                                if (status.first || status.second) "状态异常，请退出应用" else "JNI 调用成功 · 未登录 · 未连接"
                            } catch (_: LinkageError) {
                                "原生库或 JNI 接口不可用，请检查设备架构"
                            } catch (_: RuntimeException) {
                                "读取状态失败，请重新检查"
                            }
                        }
                    } finally { busy = false }
                }
            }, Modifier.fillMaxWidth(), enabled = !busy)
            Text("MIT · Copyright © 2026 Wupp Contributors", fontSize = 12.sp, color = dsColors.text2)
        }
    }
}
