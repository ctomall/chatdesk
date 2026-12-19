package com.ctomall.chatdesk

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun bridgeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "--:--"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

private fun bridgeLineStatus(status: String): String = when (status.uppercase()) {
    "SENDING" -> "发送中…"
    "SENT" -> "已发送"
    "DELIVERED" -> "已送达"
    "READ" -> "已读"
    "PLAYED" -> "已播放"
    "FAILED" -> "发送失败"
    else -> status
}

private fun prepareOutboundImage(context: android.content.Context, uri: Uri): File? {
    val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
    val ext = when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        else -> "jpg"
    }
    val dir = File(context.cacheDir, "chatdesk_out").apply { mkdirs() }
    val file = File(dir, "img_${System.currentTimeMillis()}.$ext")
    context.contentResolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } } ?: return null
    return if (file.length() > 0L) file else null
}

private data class OutboundDocument(val file: File, val name: String, val mime: String)

private fun prepareOutboundDocument(context: android.content.Context, uri: Uri): OutboundDocument? {
    val resolver = context.contentResolver
    var name = "file_${System.currentTimeMillis()}"
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it.substringAfterLast('/').substringAfterLast('\\') }
        }
    }
    val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
    val dir = File(context.cacheDir, "chatdesk_out").apply { mkdirs() }
    val safe = name.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_").take(100).ifBlank { "file" }
    val file = File(dir, "doc_${System.currentTimeMillis()}_$safe")
    resolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } } ?: return null
    if (file.length() <= 0L) return null
    return OutboundDocument(file, name, mime)
}

private fun formatBridgeBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

@Composable
private fun BridgeQrCode(code: String) {
    val bitmap = remember(code) {
        runCatching {
            val size = 640
            val matrix = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 1))
            val pixels = IntArray(size * size)
            for (y in 0 until size) for (x in 0 until size) pixels[y * size + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(), contentDescription = "ChatDesk 配对二维码", contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(androidx.compose.ui.graphics.Color.White).padding(10.dp)
        )
    }
}

private fun bridgePhaseLabel(phase: String): String = when (phase) {
    "idle" -> "尚未启动"
    "starting", "connecting" -> "正在连接"
    "qr" -> "等待扫码"
    "requestingCode" -> "正在请求配对码"
    "pairCode" -> "等待输入配对码"
    "connected" -> "已连接"
    "disconnected" -> "已断开"
    "logged_out" -> "已退出登录"
    "error" -> "连接失败"
    else -> phase
}

@Composable
fun ChatDeskLinkScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val state = manager.state
    val cache = manager.cache
    var phone by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(Unit) { manager.start() }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("连接 WhatsApp", onBack = { store.goBack() }) { DsChip("ChatDesk Bridge") }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) { AppIcon("link", size = 22.dp, tint = c.accentInk) }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("ChatDesk 自有协议桥", color = c.text, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
                            Text("Rust crate · whatsapp-rust (MIT) · 自有 JNI 与事件信封", color = c.text2, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("这是 ChatDesk 自己构建的 WhatsApp 协议桥：连接、配对、状态与文本消息都走自有 JNI 和自有事件契约。会话密钥保存在本机应用目录；不加载第三方客户端二进制。", color = c.text2, fontSize = 13.sp, lineHeight = 19.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).clip(RoundedCornerShape(5.dp)).background(if (state.connected) c.accent else if (state.phase == "error") c.danger else c.text3))
                        Spacer(Modifier.width(7.dp))
                        Text(bridgePhaseLabel(state.phase), color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        if (state.connected && state.ownJid.isNotBlank()) { Spacer(Modifier.width(7.dp)); Text(state.ownJid, color = c.text2, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                    if (state.message.isNotBlank()) Text(state.message, color = if (state.phase == "error") c.danger else c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DsButton(if (state.connected) "重新连接" else "启动并连接", { manager.connect() }, kind = ButtonKind.Primary, icon = "link", small = true)
                        if (state.phase != "idle") DsButton("断开", { manager.disconnect() }, kind = ButtonKind.Soft, icon = "close", small = true)
                        DsButton("真实会话 (${cache.threads.size})", { store.navigate(Screen.BridgeChats) }, kind = ButtonKind.Soft, icon = "chat", small = true)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("桥版本 ${manager.nativeVersion.ifBlank { "未加载" }} · ChatDesk 自有 Rust 协议桥", color = c.text3, fontSize = 11.5.sp)
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("二维码配对", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    val qr = state.qrCode
                    if (qr.isNullOrBlank()) {
                        Text("点击“启动并连接”后，这里会显示 whatsapp-rust 发出的二维码。若未出现，查看状态说明并重试。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    } else {
                        Spacer(Modifier.height(8.dp))
                        BridgeQrCode(qr)
                        Spacer(Modifier.height(7.dp))
                        Text("用手机官方 WhatsApp → 已关联的设备 → 关联设备，扫描此二维码。二维码来自自有桥的 pairing.qr 事件。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column {
                    Text("手机号配对码", color = c.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(5.dp))
                    OutlinedTextField(
                        phone, { phone = it.filter { ch -> ch.isDigit() || ch == ' ' || ch == '+' } }, Modifier.fillMaxWidth(),
                        placeholder = { Text("国家码 + 手机号，例如 8613800000000") }, singleLine = true,
                        shape = RoundedCornerShape(14.dp), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                    )
                    Spacer(Modifier.height(7.dp))
                    DsButton("用手机号请求配对码", { manager.requestPairCode(phone) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "key", enabled = phone.any { it.isDigit() })
                    val code = state.pairCode
                    if (!code.isNullOrBlank()) {
                        Spacer(Modifier.height(9.dp))
                        Text(code, color = c.accentInk, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, modifier = Modifier.align(Alignment.CenterHorizontally))
                        Text("在手机官方 WhatsApp 的“关联设备 → 用手机号关联”中输入这串配对码。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
                Text("风险与范围：这是非官方客户端，可能违反 WhatsApp 服务条款并导致账号限流或受限；仅绑定本人账号，不用于批量或骚扰。自有桥已接入文本/媒体/位置/联系人名片/投票/引用/星标/清空删除/消失消息/链接预览等消息能力，以及群组、联系人资料/标签/头像/在线/输入状态、真实隐私设置和 WhatsApp 状态（查看、已看、回应、私聊回复、文本发布、媒体下载）；语音/视频通话单独立项暂未接入，目录与语音输入按约定不做。真实配对与收发需要本人手机确认，自动化环境未验证真实账号。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
fun ChatDeskBridgeChatsScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val cache = manager.cache
    val threads = cache.threads.sortedByDescending { it.lastTimestamp }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("真实会话", onBack = { store.goBack() }) { DsChip("${threads.size} 个会话") }
        if (threads.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(36.dp))
                DsEmptyState("chat", "还没有真实会话", "从聊天页“＋”可主动发起 WhatsApp 私聊；连接后也会同步已有会话与联系人。")
                DsButton("去连接 WhatsApp", { store.navigate(Screen.Link) }, kind = ButtonKind.Primary, icon = "link")
            }
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                item {
                    Text("来自 ChatDesk 自有桥的 message.received / message.sent 事件 · 本机缓存", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
                }
                items(threads, key = { it.jid }) { thread ->
                    val name = manager.threadName(thread.jid)
                    Row(
                        Modifier.fillMaxWidth().pressClickable(scaleDown = 0.99f, onClick = { store.navigate(Screen.BridgeChat(thread.jid)) }).padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DsAvatar("sky", initials = name.take(2).uppercase(), name = name, size = 48.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = c.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(thread.lastText.ifBlank { "等待消息…" }, color = c.text2, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                        }
                        Text(bridgeTime(thread.lastTimestamp), color = c.text3, fontSize = 11.sp)
                    }
                    Box(Modifier.fillMaxWidth().padding(start = 75.dp).height(1.dp).background(c.line.copy(alpha = .45f)))
                }
            }
        }
    }
}

@Composable
fun ChatDeskBridgeChatDetailScreen(store: ChatDeskStore, chatJid: String) {
    val c = dsColors
    val context = LocalContext.current
    val manager = remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val state = manager.state
    val cache = manager.cache
    val lines = cache.messages[chatJid].orEmpty().sortedBy { it.timestamp }
    val connected = state.phase == "connected"
    val name = manager.threadName(chatJid)
    var draft by rememberSaveable(chatJid) { mutableStateOf("") }
    var actionTargetId by remember { mutableStateOf<String?>(null) }
    var editTargetId by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }
    var revokeTargetId by remember { mutableStateOf<String?>(null) }
    val actionTarget = actionTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val editTarget = editTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val revokeTarget = revokeTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val scope = rememberCoroutineScope()
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            scope.launch {
                val file = withContext(Dispatchers.IO) { runCatching { prepareOutboundImage(context, uri) }.getOrNull() }
                if (file == null) {
                    store.showToast("无法读取所选图片")
                } else {
                    manager.sendImage(chatJid, file.absolutePath, caption, mime)
                    draft = ""
                }
            }
        }
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { prepareOutboundDocument(context, uri) }.getOrNull() }
                if (picked == null) {
                    store.showToast("无法读取所选文件")
                } else {
                    manager.sendDocument(chatJid, picked.file.absolutePath, picked.name, picked.mime, caption)
                    draft = ""
                }
            }
        }
    }
    fun submit() {
        val text = draft.trim()
        if (text.isEmpty()) return
        manager.sendText(chatJid, text)
        draft = ""
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(name, onBack = { store.goBack() }) {
            DsChip(if (connected) "已连接" else "未连接", background = if (connected) c.accentSoft else c.surface2, foreground = if (connected) c.accentInk else c.text2)
        }
        if (lines.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(36.dp))
                DsEmptyState("chat", "还没有消息", "连接后输入文字发送第一条真实消息。")
            }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                items(lines, key = { it.id }) { line ->
                    val mine = line.fromMe
                    val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Column(
                            Modifier.widthIn(max = 310.dp).clip(shape).pressClickable(scaleDown = 0.985f, onClick = { actionTargetId = line.id })
                                .background(if (mine) c.accentSoft else c.surface).border(1.dp, if (mine) c.accent.copy(alpha = .22f) else c.line, shape).padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (!mine && line.senderName.isNotBlank()) Text(line.senderName, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            if (line.deleted) Text("此消息已撤回", color = c.text2, fontSize = 14.sp, lineHeight = 21.sp)
                            else if (line.msgType.uppercase() == "IMAGE" && line.mediaPath.isNotBlank()) {
                                val imageFile = File(line.mediaPath)
                                val image = remember(line.mediaPath, imageFile.length()) {
                                    if (imageFile.isFile) runCatching { BitmapFactory.decodeFile(imageFile.absolutePath)?.asImageBitmap() }.getOrNull() else null
                                }
                                if (image != null) {
                                    Image(image, contentDescription = "图片消息", contentScale = ContentScale.Crop, modifier = Modifier.widthIn(max = 220.dp).heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp)))
                                    if (line.text.isNotBlank() && line.text != "[图片]") { Spacer(Modifier.height(4.dp)); Text(line.text, color = c.text, fontSize = 15.sp, lineHeight = 21.sp) }
                                } else Text(line.text.ifBlank { "[图片]" }, color = c.text, fontSize = 15.sp, lineHeight = 21.sp)
                            }
                            else if (line.msgType.uppercase() == "DOCUMENT") {
                                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(c.surface2).padding(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) { AppIcon("doc", size = 19.dp, tint = c.accentInk) }
                                        Spacer(Modifier.width(8.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(line.fileName.ifBlank { "文件" }, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${formatBridgeBytes(line.fileSize)} · ${line.mimeType.ifBlank { "application/octet-stream" }}", color = c.text2, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (line.text.isNotBlank() && !line.text.startsWith("[文件]")) {
                                        Spacer(Modifier.height(4.dp)); Text(line.text, color = c.text, fontSize = 15.sp, lineHeight = 21.sp)
                                    }
                                }
                            }
                            else Text(line.text, color = c.text, fontSize = 15.sp, lineHeight = 21.sp)
                            if (line.msgType.uppercase() == "IMAGE" && line.mediaPath.isBlank() && !line.deleted) {
                                Text("点按可下载图片", color = c.text3, fontSize = 10.sp, modifier = Modifier.padding(top = 2.dp))
                            }
                            if (line.reaction.isNotBlank()) Text(line.reaction, color = c.text, fontSize = 17.sp, modifier = Modifier.padding(top = 2.dp))
                            Row(Modifier.padding(top = 3.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(bridgeTime(line.timestamp), color = c.text3, fontSize = 10.sp)
                                if (line.edited && !line.deleted) Text("已编辑", color = c.text3, fontSize = 10.sp)
                                if (mine) Text(bridgeLineStatus(line.status), color = if (line.status == "FAILED") c.danger else c.text3, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
        if (connected) {
            Row(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
                DsIconButton(
                    "image", "发送图片",
                    { runCatching { imagePicker.launch(arrayOf("image/*")) }.onFailure { store.showToast("无法打开图片选择器") } },
                    size = 44.dp, iconSize = 23.dp, tint = c.text2
                )
                DsIconButton(
                    "paperclip", "发送文件",
                    { runCatching { documentPicker.launch(arrayOf("*/*")) }.onFailure { store.showToast("无法打开文件选择器") } },
                    size = 44.dp, iconSize = 23.dp, tint = c.text2
                )
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it }, modifier = Modifier.weight(1f), placeholder = { Text("输入真实消息…") }, maxLines = 4,
                    shape = RoundedCornerShape(22.dp), textStyle = TextStyle(color = c.text, fontSize = 15.sp, lineHeight = 21.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = if (draft.contains('\n')) ImeAction.Default else ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() })
                )
                Spacer(Modifier.width(6.dp))
                DsIconButton("send", "发送消息", { submit() }, size = 46.dp, iconSize = 23.dp, background = if (draft.isNotBlank()) c.accent else c.surface2, tint = if (draft.isNotBlank()) c.onAccent else c.text3)
            }
        } else {
            Row(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("未连接 WhatsApp，不能发送", color = c.text2, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                DsButton("去连接", { store.navigate(Screen.Link) }, kind = ButtonKind.Primary, icon = "link", small = true)
            }
        }
    }
    if (actionTarget != null) {
        val target = actionTarget
        AlertDialog(
            onDismissRequest = { actionTargetId = null },
            title = { Text("消息操作") },
            text = {
                Column {
                    if (target.deleted) {
                        Text("此消息已撤回。", color = c.text2, fontSize = 13.sp)
                    } else {
                        Text("发送表情回应：", color = c.text2, fontSize = 12.5.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (emoji in listOf("👍", "❤️", "😂", "😮", "😢", "🙏")) {
                                Text(emoji, fontSize = 24.sp, modifier = Modifier.pressClickable(scaleDown = 0.85f, onClick = {
                                    if (target.reaction == emoji) manager.sendReaction(chatJid, target, "") else manager.sendReaction(chatJid, target, emoji)
                                    actionTargetId = null
                                }).padding(4.dp))
                            }
                        }
                        if (target.msgType.uppercase() == "IMAGE" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载图片", { manager.downloadImage(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.fromMe) {
                            Spacer(Modifier.height(9.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DsButton("编辑", { editText = target.text; editTargetId = target.id; actionTargetId = null }, kind = ButtonKind.Soft, icon = "pencil", small = true, enabled = target.msgType.equals("TEXT", ignoreCase = true) && target.id.isNotBlank() && !target.id.startsWith("local-"))
                                DsButton("撤回", { revokeTargetId = target.id; actionTargetId = null }, kind = ButtonKind.Soft, icon = "delete", small = true, enabled = target.id.isNotBlank() && !target.id.startsWith("local-"))
                            }
                        } else {
                            Text("对方的消息只能发送表情回应。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton({ actionTargetId = null }) { Text("关闭") } }
        )
    }
    if (editTarget != null) {
        val target = editTarget
        AlertDialog(
            onDismissRequest = { editTargetId = null },
            title = { Text("编辑消息") },
            text = {
                OutlinedTextField(editText, { editText = it }, Modifier.fillMaxWidth(), placeholder = { Text("新的消息正文") }, maxLines = 5, shape = RoundedCornerShape(14.dp))
            },
            confirmButton = {
                TextButton({ manager.editMessage(chatJid, target, editText); editTargetId = null }, enabled = editText.trim().isNotEmpty()) { Text("保存并编辑") }
            },
            dismissButton = { TextButton({ editTargetId = null }) { Text("取消") } }
        )
    }
    if (revokeTarget != null) {
        val target = revokeTarget
        AlertDialog(
            onDismissRequest = { revokeTargetId = null },
            title = { Text("撤回这条消息？") },
            text = { Text("这会向对方撤回你发送的这条真实消息；撤回后本机显示“此消息已撤回”。") },
            confirmButton = { TextButton({ manager.revokeMessage(chatJid, target); revokeTargetId = null }) { Text("撤回", color = c.danger) } },
            dismissButton = { TextButton({ revokeTargetId = null }) { Text("取消") } }
        )
    }
}
