package com.ctomall.chatdesk

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun PrivacySwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 3.dp))
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun WuppPrivacyScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val connected = manager.state.phase == "connected"
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("隐私与在线设置", onBack = { store.goBack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            DsCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(if (connected) "shield" else "lock", size = 24.dp, tint = c.accentInk)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(if (connected) "协议桥已连接" else "协议桥未连接", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("以下开关只影响 ChatDesk 的真实协议桥会话；本机工作台记录不受影响。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth()) {
                    Text("在线与已读", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, top = 12.dp))
                    PrivacySwitchRow(
                        "幽灵在线（Ghost Presence）",
                        "通过原生 nativeSetGhostPresence 请求冻结最后在线时间并隐藏在线/输入状态。效果取决于 WhatsApp 服务端规则，不保证完全隐身，也不代表零封号风险。",
                        manager.ghostPresence,
                        { manager.updateGhostPresence(it) }
                    )
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(c.line))
                    PrivacySwitchRow(
                        "发送已读回执",
                        "开启后：打开真实会话时调用 nativeMarkReadManual 上报最近 25 条来消息的已读；查看他人状态时上报已查看。关闭后只在本地标记已读/已查看，不向对方发送网络回执；已经发出的回执无法撤回。",
                        manager.sendReadReceipts,
                        { manager.updateSendReadReceipts(it) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "说明：ChatDesk 当前不会主动发送“正在输入”或“录音中”状态，因此隐藏输入提示要等后续接入输入状态发送后才产生实际意义。已读/媒体回执由 Wupp 原生桥批量发送；“幽灵在线”在连接初始化时按本机偏好应用。\n\n偏好保存在本机 SharedPreferences（wupp_privacy）。如更换账号，回执偏好保留；幽灵在线只对当前协议桥运行时生效。",
                color = c.text3, fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(12.dp))
            DsButton("备份与恢复真实数据缓存", { store.navigate(Screen.WuppBackup) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "storage")
            Spacer(Modifier.height(12.dp))
            if (!connected) {
                DsEmptyState("lock", "当前未连接", "连接 WhatsApp 后这里的开关才会应用到真实协议桥；在此之前可先设置偏好。")
                DsButton("去连接", { store.navigate(Screen.Link) }, kind = ButtonKind.Primary, icon = "link")
            } else {
                DsButton("刷新在线状态", { manager.refreshOwnProfile() }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "refresh")
            }
        }
    }
}
