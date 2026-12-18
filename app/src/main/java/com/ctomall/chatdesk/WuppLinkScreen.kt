package com.ctomall.chatdesk

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

private fun qrBitmap(content: String, size: Int = 640): androidx.compose.ui.graphics.ImageBitmap? = runCatching {
    val matrix = QRCodeWriter().encode(
        content, BarcodeFormat.QR_CODE, size, size,
        mapOf(EncodeHintType.MARGIN to 1, EncodeHintType.CHARACTER_SET to "UTF-8")
    )
    val pixels = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) {
        pixels[y * size + x] = if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    }
    Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
}.getOrNull()

private fun phaseLabel(phase: String): String = when (phase) {
    "idle" -> "尚未连接"
    "starting" -> "正在连接"
    "qr" -> "等待扫码"
    "requestingCode" -> "正在请求配对码"
    "pairCode" -> "等待输入配对码"
    "paired" -> "正在完成登录"
    "connected" -> "已连接"
    "expired" -> "二维码已过期"
    "disconnected" -> "已断开"
    "loggedOut" -> "已退出登录"
    "error" -> "连接失败"
    else -> phase
}

@Composable
private fun BridgeNote(title: String, body: String, modifier: Modifier = Modifier) {
    val c = dsColors
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
        if (title.isNotBlank()) {
            Text(title, color = c.text, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }
        Text(body, color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp)
    }
}

@Composable
fun WuppLinkScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val repo = remember(context) { WuppDataStore.get(context) }
    val syncedChats = repo.data.chats.size
    val state = manager.state
    val clipboard = LocalClipboardManager.current
    var phone by rememberSaveable { mutableStateOf("") }
    var showLogout by remember { mutableStateOf(false) }
    val qr = remember(state.qrCode) { state.qrCode?.let { qrBitmap(it) } }

    // Entering this screen is an explicit user action. It generates a link QR / reconnects an existing session.
    LaunchedEffect(manager) { manager.start() }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("连接 WhatsApp", onBack = { store.goBack() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 6.dp, bottom = 30.dp)) {
            DsCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("协议桥", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                        DsChip(phaseLabel(state.phase), background = if (state.phase == "connected") c.accentSoft else c.surface2, foreground = if (state.phase == "connected") c.accentInk else c.text2)
                    }
                    Text(state.message.ifBlank { "点击下方按钮开始连接 WhatsApp。" }, color = if (state.phase == "error") c.danger else c.text2, fontSize = 13.5.sp, lineHeight = 20.sp)
                    if (state.ownJid.isNotBlank()) {
                        Text("当前账号：${state.ownJid}", color = c.text2, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                    }
                    if (state.phase in listOf("starting", "requestingCode", "paired") && state.qrCode == null && state.pairCode == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = c.accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(9.dp))
                            Text("正在等待 WhatsApp 响应，请保持网络畅通…", color = c.text2, fontSize = 12.5.sp)
                        }
                    }
                    if (state.phase == "idle") {
                        DsButton("开始连接", { manager.start() }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "link")
                    }
                }
            }

            if (syncedChats > 0 || state.phase == "connected") {
                Spacer(Modifier.height(12.dp))
                DsButton(
                    if (syncedChats > 0) "查看真实会话（$syncedChats 个）" else "查看真实会话（等待同步）",
                    { store.navigate(Screen.WuppChats) },
                    Modifier.fillMaxWidth(),
                    kind = ButtonKind.Soft,
                    icon = "chat"
                )
            }
            Spacer(Modifier.height(10.dp))
            DsButton("隐私与在线设置", { store.navigate(Screen.WuppPrivacy) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "lock")

            state.qrCode?.let { code ->
                Spacer(Modifier.height(14.dp))
                DsCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("在官方 WhatsApp 中关联此设备", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(5.dp))
                        Text("手机 WhatsApp → 设置 → 已关联的设备 → 关联新设备，然后扫描二维码。", color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        if (qr != null) {
                            Box(Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(8.dp)) {
                                Image(bitmap = qr, contentDescription = "WhatsApp 设备关联二维码", modifier = Modifier.size(248.dp))
                            }
                        } else {
                            Text("二维码渲染失败，可点击“重新生成二维码”。", color = c.danger, fontSize = 13.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("二维码只用于把你本人的账号关联到此应用；不要分享给他人。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(4.dp))
                        DsTextButton("复制二维码内容", { clipboard.setText(AnnotatedString(code)); store.showToast("二维码内容已复制") }, fontSize = 12)
                    }
                }
            }

            state.pairCode?.let { code ->
                Spacer(Modifier.height(14.dp))
                DsCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("在手机上输入配对码", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text("手机 WhatsApp → 已关联的设备 → 关联新设备 → 改用手机号关联，然后输入下面的 8 位配对码。", color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        SelectionContainer {
                            Text(code, color = c.accentInk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, letterSpacing = 2.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        DsButton("复制配对码", { clipboard.setText(AnnotatedString(code)); store.showToast("配对码已复制") }, kind = ButtonKind.Soft, icon = "copy", small = true)
                    }
                }
            }

            if (state.phase !in listOf("connected", "paired")) {
                Spacer(Modifier.height(14.dp))
                DsCard(Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("改用手机号配对", color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text("输入包含国家代码的手机号。应用向 WhatsApp 请求配对码后，需要你在官方手机上确认；本应用不会自动输入验证码。", color = c.text2, fontSize = 12.5.sp, lineHeight = 19.sp)
                        DsSearchField(phone, { phone = it }, placeholder = "例如 +86 138 0000 0000")
                        DsButton("获取配对码", { manager.requestPairCode(phone) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "key", enabled = phone.count { it.isDigit() } >= 7 && !state.busy && state.phase !in listOf("starting", "requestingCode", "paired"))
                    }
                }
            }

            if (state.qrCode == null && state.pairCode == null && state.phase !in listOf("idle", "starting", "requestingCode", "paired", "connected")) {
                Spacer(Modifier.height(14.dp))
                DsEmptyState("link", phaseLabel(state.phase), "保持官方 WhatsApp 登录在手机上，再重新生成二维码或重新连接。")
            }

            Spacer(Modifier.height(14.dp))
            if (state.phase != "connected") {
                DsButton(
                    if (state.phase in listOf("error", "expired", "disconnected", "loggedOut")) "重新连接 / 重新生成二维码" else "重新生成二维码",
                    { manager.reconnect() },
                    Modifier.fillMaxWidth(), kind = ButtonKind.Primary, icon = "refresh",
                    enabled = state.phase !in listOf("idle", "starting", "requestingCode", "paired") && !state.busy
                )
                Spacer(Modifier.height(8.dp))
            }
            if (state.phase in listOf("qr", "pairCode", "paired", "connected")) {
                DsButton("断开连接", { manager.disconnect() }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "close", enabled = !state.busy || state.phase == "connected")
                Spacer(Modifier.height(8.dp))
            }
            if (state.phase in listOf("connected", "paired")) {
                DsButton("退出登录并解除此设备", { showLogout = true }, Modifier.fillMaxWidth(), kind = ButtonKind.Ghost, icon = "delete", enabled = !state.busy)
                Spacer(Modifier.height(8.dp))
            }

            if (state.phase == "connected") {
                BridgeNote("协议桥已连接", "已使用真实的 Wupp Rust 协议桥建立会话。本阶段只接入登录/连接；真实消息、联系人和媒体收发将在后续阶段逐项接入，当前聊天页仍只显示本机记录。")
                Spacer(Modifier.height(12.dp))
            }
            BridgeNote(
                "使用边界与风险",
                "ChatDesk 是独立的非官方客户端，与 WhatsApp 无隶属或背书关系。连接采用 Wupp v1.1.2 的 MIT 许可原生桥，可能违反 WhatsApp 服务条款，存在限流或账号受限风险。请只绑定你本人的账号，并保持官方 WhatsApp 登录。当前只初始化会话并请求配对；没有批量发送、自动加人或绕过验证的功能。"
            )
            Spacer(Modifier.height(10.dp))
            Text("Wupp v1.1.2 · MIT · Copyright © 2026 Wupp Contributors", color = c.text3, fontSize = 11.5.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
    if (showLogout) {
        AlertDialog(
            onDismissRequest = { showLogout = false },
            title = { Text("退出并解除登录？") },
            text = { Text("这会通知 WhatsApp 移除此设备的关联，并清除原生桥保存的登录会话。之后需要重新扫码或手机号配对。本机聊天记录不会被删除。") },
            confirmButton = {
                TextButton({ showLogout = false; manager.logout() }) { Text("退出登录", color = c.danger) }
            },
            dismissButton = { TextButton({ showLogout = false }) { Text("取消") } }
        )
    }
}
