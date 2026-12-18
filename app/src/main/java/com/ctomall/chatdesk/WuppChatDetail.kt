package com.ctomall.chatdesk

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val WUPP_MEDIA_TYPES = setOf("IMAGE", "VIDEO", "GIF", "PTT", "AUDIO", "DOCUMENT")

private data class PickedMedia(val file: File, val name: String, val mime: String)

private fun prepareOutboundMedia(context: Context, uri: Uri): PickedMedia? {
    val resolver = context.contentResolver
    var name = "media_${System.currentTimeMillis()}"
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() }?.let { name = it.substringAfterLast('/').substringAfterLast('\\') }
        }
    }
    val mime = resolver.getType(uri)?.takeIf { it.isNotBlank() } ?: when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "mp4" -> "video/mp4"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        "ogg", "opus" -> "audio/ogg"
        "pdf" -> "application/pdf"
        "txt" -> "text/plain"
        else -> "application/octet-stream"
    }
    val dir = File(context.cacheDir, "wupp_out").apply { mkdirs() }
    val safeName = name.replace(Regex("[^A-Za-z0-9._\\-\\u4e00-\\u9fff]"), "_").take(100).ifBlank { "media" }
    val file = File(dir, "${System.currentTimeMillis()}_$safeName")
    resolver.openInputStream(uri)?.use { input -> file.outputStream().use { output -> input.copyTo(output) } } ?: return null
    if (file.length() <= 0L) { file.delete(); return null }
    return PickedMedia(file, name, mime)
}

private fun formatMediaSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(java.util.Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun mediaIcon(type: String): String = when (type.uppercase()) {
    "IMAGE" -> "image"
    "VIDEO", "GIF" -> "camera"
    "PTT", "AUDIO" -> "mic"
    else -> "doc"
}

private fun mediaTitle(m: WuppMessage): String = when (m.msgType.uppercase()) {
    "IMAGE" -> m.fileName.ifBlank { "图片" }
    "VIDEO" -> m.fileName.ifBlank { "视频" }
    "GIF" -> m.fileName.ifBlank { "GIF" }
    "PTT" -> "语音消息"
    "AUDIO" -> m.fileName.ifBlank { "音频" }
    "DOCUMENT" -> m.fileName.ifBlank { "文件" }
    else -> m.fileName.ifBlank { m.msgType }
}

@Composable
fun WuppChatDetailScreen(store: ChatDeskStore, chatJid: String) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val bridgeState = manager.state
    val connected = bridgeState.phase == "connected"
    val data = repo.data
    val chat = data.chats.firstOrNull { it.jid == chatJid }
    val messages = data.messages[chatJid].orEmpty().sortedBy { it.timestamp }
    val name = chat?.let { wuppDisplayName(it, data) } ?: data.names[chatJid].orEmpty().ifBlank { wuppShortJid(chatJid) }
    val clipboard = LocalClipboardManager.current
    var draft by rememberSaveable(chatJid) { mutableStateOf(WuppLocalTools.getDraft(context, chatJid)) }
    var searchOpen by rememberSaveable(chatJid) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(chatJid) { mutableStateOf("") }
    var showQuickReplies by remember { mutableStateOf(false) }
    var quickReplies by remember { mutableStateOf(WuppLocalTools.getQuickReplies(context)) }
    var newQuickReply by remember { mutableStateOf("") }
    val visibleMessages = remember(messages, searchQuery, data.names, data.contacts, data.ownProfile) {
        WuppLocalTools.searchMessages(messages, data, searchQuery)
    }
    var replyToId by rememberSaveable(chatJid) { mutableStateOf("") }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var reactionTargetId by remember { mutableStateOf<String?>(null) }
    var editTargetId by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }
    var revokeTargetId by remember { mutableStateOf<String?>(null) }
    var showPoll by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptionsText by remember { mutableStateOf("") }
    var pollMultiple by remember { mutableStateOf(false) }
    val selected = selectedId?.let { id -> messages.firstOrNull { it.id == id } }
    val replyTo = replyToId.takeIf { it.isNotBlank() }?.let { id -> messages.firstOrNull { it.id == id } }
    val reactionTarget = reactionTargetId?.let { id -> messages.firstOrNull { it.id == id } }
    val editTarget = editTargetId?.let { id -> messages.firstOrNull { it.id == id } }
    val revokeTarget = revokeTargetId?.let { id -> messages.firstOrNull { it.id == id } }
    val scope = rememberCoroutineScope()

    fun openLocal(path: String, mime: String) {
        val file = File(path)
        if (!file.isFile) { store.showToast("文件不存在或已清理"); return }
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime.ifBlank { "*/*" })
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(Intent.createChooser(intent, "打开媒体"))
        }.onFailure { store.showToast("没有可用于打开此文件的应用") }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            val q = replyTo
            val qid = q?.id.orEmpty()
            val qsender = if (q == null) "" else if (q.fromMe) data.selfJid else q.senderJid
            val qbody = if (q == null) "" else wuppMessageDisplay(q, data).lineSequence().firstOrNull().orEmpty()
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { prepareOutboundMedia(context, uri) }.getOrNull() }
                if (picked == null) {
                    store.showToast("无法读取所选文件")
                } else {
                    manager.sendMedia(chatJid, picked.file.absolutePath, picked.name, picked.mime, caption, qid, qsender, qbody)
                    draft = ""
                    WuppLocalTools.setDraft(context, chatJid, "")
                    replyToId = ""
                }
            }
        }
    }

    fun submit() {
        val text = draft.trim()
        if (text.isEmpty()) return
        if (!connected) { store.navigate(Screen.Link); return }
        val q = replyTo
        manager.sendText(
            chatJid, text,
            quotedId = q?.id.orEmpty(),
            quotedSender = if (q == null) "" else if (q.fromMe) data.selfJid else q.senderJid,
            quotedBody = if (q == null) "" else wuppMessageDisplay(q, data).lineSequence().firstOrNull().orEmpty()
        )
        draft = ""
        WuppLocalTools.setDraft(context, chatJid, "")
        replyToId = ""
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar(name, onBack = { store.goBack() }) {
            if (chat?.isGroup == true) DsChip("群组")
            if (connected) DsChip("已连接", background = c.accentSoft, foreground = c.accentInk)
            if (connected) DsIconButton("list", "发起投票", { showPoll = true })
            DsIconButton("search", "搜索会话消息", { searchOpen = !searchOpen; if (!searchOpen) searchQuery = "" })
        }
        if (searchOpen) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    DsSearchField(searchQuery, { searchQuery = it }, placeholder = "搜索消息、文件名或发送者")
                }
                DsIconButton("close", "关闭搜索", { searchOpen = false; searchQuery = "" })
            }
        }
        if (connected) {
            val pinned = (chat?.pinned ?: 0) > 0
            val muted = chat?.muted == true
            val archived = chat?.archived == true
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                DsButton(if (pinned) "取消置顶" else "置顶", { manager.setPinned(chatJid, !pinned) }, kind = ButtonKind.Soft, icon = "pin", small = true)
                DsButton(if (muted) "取消静音" else "静音", { manager.setMuted(chatJid, !muted) }, kind = ButtonKind.Soft, icon = if (muted) "bell" else "bell-off", small = true)
                DsButton(if (archived) "取消归档" else "归档", { manager.setArchived(chatJid, !archived) }, kind = ButtonKind.Soft, icon = "archive", small = true)
            }
        }
        if (messages.isEmpty() || visibleMessages.isEmpty()) {
            Column(Modifier.weight(1f).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(36.dp))
                if (messages.isEmpty()) DsEmptyState("chat", "这个会话还没有消息", "连接 WhatsApp 后输入文字发送第一条消息。")
                else DsEmptyState("search", "没有匹配的消息", "换个关键词试试，或关闭搜索查看全部消息。")
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                items(visibleMessages, key = { it.id }) { m ->
                    val mine = m.fromMe
                    val bubbleColor = if (mine) c.accentSoft else c.surface
                    val borderColor = if (mine) c.accent.copy(alpha = .22f) else c.line
                    val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
                        Column(
                            Modifier.widthIn(max = 310.dp).clip(shape)
                                .pressClickable(scaleDown = 0.985f, onClick = {
                                    selectedId = if (selectedId == m.id) null else m.id
                                    reactionTargetId = null
                                })
                                .background(bubbleColor).border(1.dp, borderColor, shape).padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            if (chat?.isGroup == true && !mine) {
                                val sender = m.senderName.ifBlank { data.names[m.senderJid].orEmpty() }.ifBlank { wuppShortJid(m.senderJid) }
                                Text(sender, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                            }
                            if (m.quotedId.isNotBlank() || m.quotedBody.isNotBlank()) {
                                Column(
                                    Modifier.fillMaxWidth().padding(bottom = 5.dp).clip(RoundedCornerShape(8.dp))
                                        .background(c.accent.copy(alpha = .10f)).padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text("回复", color = c.accentInk, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    Text(m.quotedBody.ifBlank { "引用消息" }, color = c.text2, fontSize = 12.sp, maxLines = 2)
                                }
                            }
                            if (m.msgType.uppercase() == "POLL") {
                                WuppPollContent(m) { selection -> manager.votePoll(chatJid, m.id, selection) }
                            } else {
                                val mediaType = m.msgType.uppercase()
                                val localFile = m.mediaPath.takeIf { it.isNotBlank() }?.let { File(it) }
                                val imageBitmap: ImageBitmap? = if (mediaType == "IMAGE" && localFile?.isFile == true) {
                                    remember(m.mediaPath, localFile.length()) { runCatching { BitmapFactory.decodeFile(m.mediaPath)?.asImageBitmap() }.getOrNull() }
                                } else null
                                when {
                                    imageBitmap != null -> {
                                        Image(
                                            bitmap = imageBitmap, contentDescription = "图片消息", contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(12.dp))
                                        )
                                        val cap = m.caption.ifBlank { m.text }
                                        if (cap.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(cap, color = c.text, fontSize = 15.sp, lineHeight = 21.sp) }
                                    }
                                    mediaType in WUPP_MEDIA_TYPES && localFile?.isFile == true -> {
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(c.field.copy(alpha = .65f))
                                                .pressClickable(scaleDown = 0.985f, onClick = { openLocal(localFile.absolutePath, m.mimeType) })
                                                .padding(horizontal = 9.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(c.accentSoft), contentAlignment = Alignment.Center) {
                                                AppIcon(mediaIcon(mediaType), size = 20.dp, tint = c.accentInk)
                                            }
                                            Spacer(Modifier.width(8.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(mediaTitle(m), color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                                Text("${formatMediaSize(localFile.length())} · 点按用系统应用打开", color = c.text2, fontSize = 10.5.sp)
                                            }
                                        }
                                        val cap = m.caption.ifBlank { m.text }
                                        if (cap.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(cap, color = c.text, fontSize = 15.sp, lineHeight = 21.sp) }
                                    }
                                    else -> Text(wuppMessageDisplay(m, data), color = c.text, fontSize = 15.sp, lineHeight = 21.sp)
                                }
                                if (mediaType in WUPP_MEDIA_TYPES && localFile?.isFile != true) {
                                    Spacer(Modifier.height(4.dp))
                                    when (m.mediaStatus.uppercase()) {
                                        "DOWNLOADING" -> Row(verticalAlignment = Alignment.CenterVertically) {
                                            AppIcon("clock", size = 14.dp, tint = c.text2)
                                            Spacer(Modifier.width(5.dp))
                                            Text("正在下载媒体…", color = c.text2, fontSize = 11.5.sp)
                                        }
                                        "FAILED" -> Column {
                                            if (m.mediaError.isNotBlank()) Text("下载失败：${m.mediaError.take(140)}", color = c.danger, fontSize = 10.5.sp, lineHeight = 15.sp)
                                            Spacer(Modifier.height(3.dp))
                                            DsButton("重试下载", { manager.requestMediaDownload(chatJid, m) }, kind = ButtonKind.Soft, icon = "download", small = true)
                                        }
                                        else -> DsButton("下载媒体", { manager.requestMediaDownload(chatJid, m) }, kind = ButtonKind.Soft, icon = "download", small = true)
                                    }
                                }
                            }
                            if (m.reactions.isNotEmpty()) {
                                Spacer(Modifier.height(4.dp))
                                Text(m.reactions.values.joinToString(" "), fontSize = 13.sp, color = c.text)
                            }
                            if (mine && m.status == "FAILED" && m.failure.isNotBlank()) {
                                Spacer(Modifier.height(3.dp))
                                Text("发送失败：${m.failure.take(160)}", color = c.danger, fontSize = 10.5.sp, lineHeight = 15.sp)
                            }
                            Spacer(Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                                if (m.editedAt > 0 && !m.deleted) Text("已编辑 · ", color = c.text3, fontSize = 10.sp)
                                if (m.isViewOnce) Text("单次查看 · ", color = c.text3, fontSize = 10.sp)
                                Text(wuppTime(m.timestamp), color = c.text3, fontSize = 10.sp)
                                if (mine) {
                                    when (m.status.orEmpty().uppercase()) {
                                        "PENDING", "SENDING" -> AppIcon("clock", size = 14.dp, tint = c.text3, modifier = Modifier.padding(start = 3.dp))
                                        "FAILED" -> AppIcon("warning", size = 14.dp, tint = c.danger, modifier = Modifier.padding(start = 3.dp))
                                        "SENT" -> AppIcon("check", size = 14.dp, tint = c.text3, modifier = Modifier.padding(start = 3.dp))
                                        "DELIVERED" -> AppIcon("doublecheck", size = 14.dp, tint = c.text3, modifier = Modifier.padding(start = 3.dp))
                                        "READ", "PLAYED" -> AppIcon("doublecheck", size = 14.dp, tint = c.check, modifier = Modifier.padding(start = 3.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (selected != null) {
            Column(Modifier.fillMaxWidth().background(c.surface).border(1.dp, c.line.copy(alpha = .7f), RoundedCornerShape(0.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("消息操作 · 点按气泡可取消选择", color = c.text3, fontSize = 11.sp, modifier = Modifier.padding(start = 4.dp, bottom = 5.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (selected.fromMe && selected.status == "FAILED" && selected.msgType.uppercase() == "TEXT") {
                        DsButton("重试发送", { manager.retrySend(chatJid, selected.id); selectedId = null }, kind = ButtonKind.Primary, icon = "refresh", small = true)
                    }
                    DsButton("回复", { replyToId = selected.id; selectedId = null }, kind = ButtonKind.Soft, icon = "chat", small = true)
                    DsButton("表情", { reactionTargetId = selected.id; selectedId = null }, kind = ButtonKind.Soft, icon = "heart", small = true)
                    if (selected.fromMe && selected.msgType.uppercase() == "TEXT" && !selected.deleted) {
                        DsButton("编辑", { editTargetId = selected.id; editText = selected.text; selectedId = null }, kind = ButtonKind.Soft, icon = "pencil", small = true)
                    }
                    if (selected.fromMe && !selected.deleted) {
                        DsButton("撤回", { revokeTargetId = selected.id; selectedId = null }, kind = ButtonKind.Ghost, icon = "delete", small = true)
                    }
                    DsButton("复制", {
                        clipboard.setText(AnnotatedString(wuppMessageDisplay(selected, data)))
                        store.showToast("消息内容已复制")
                        selectedId = null
                    }, kind = ButtonKind.Soft, icon = "copy", small = true)
                }
            }
        }
        if (reactionTarget != null) {
            Column(Modifier.fillMaxWidth().background(c.surface).padding(horizontal = 12.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("发送表情反应", color = c.text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    DsTextButton("取消", { reactionTargetId = null }, fontSize = 12)
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                    for (emoji in listOf("👍", "❤️", "😂", "😮", "😢", "🙏", "👏")) {
                        Box(Modifier.size(46.dp).pressClickable(scaleDown = 0.86f, onClick = {
                            manager.sendReaction(chatJid, reactionTarget.id, reactionTarget.senderJid, reactionTarget.fromMe, emoji)
                            reactionTargetId = null
                        }), contentAlignment = Alignment.Center) { Text(emoji, fontSize = 24.sp) }
                    }
                }
            }
        }
        if (replyTo != null) {
            Row(Modifier.fillMaxWidth().background(c.surface).padding(start = 14.dp, end = 6.dp, top = 7.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp)).background(c.accent))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text("回复 ${if (replyTo.fromMe) "自己" else replyTo.senderName.ifBlank { data.names[replyTo.senderJid].orEmpty() }.ifBlank { wuppShortJid(replyTo.senderJid) }}", color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    Text(wuppMessageDisplay(replyTo, data), color = c.text2, fontSize = 12.sp, maxLines = 1)
                }
                DsIconButton("close", "取消回复", { replyToId = "" })
            }
        }
        if (connected) {
            Row(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.Bottom) {
                DsIconButton(
                    "paperclip", "发送图片、视频、音频或文件",
                    { runCatching { mediaPicker.launch(arrayOf("*/*")) }.onFailure { store.showToast("无法打开文件选择器") } },
                    size = 44.dp, iconSize = 23.dp, tint = c.text2
                )
                DsIconButton(
                    "bolt", "常用语",
                    { showQuickReplies = true; quickReplies = WuppLocalTools.getQuickReplies(context) },
                    size = 44.dp, iconSize = 23.dp, tint = c.text2
                )
                OutlinedTextField(
                    value = draft, onValueChange = { draft = it; WuppLocalTools.setDraft(context, chatJid, it) }, modifier = Modifier.weight(1f),
                    placeholder = { Text("输入消息…") }, maxLines = 4, shape = RoundedCornerShape(22.dp),
                    textStyle = TextStyle(color = c.text, fontSize = 15.sp, lineHeight = 21.sp),
                    keyboardOptions = KeyboardOptions(imeAction = if (draft.contains('\n')) ImeAction.Default else ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() })
                )
                Spacer(Modifier.width(6.dp))
                DsIconButton(
                    "send", "发送消息", { submit() },
                    size = 46.dp, iconSize = 23.dp,
                    background = if (draft.isNotBlank()) c.accent else c.surface2,
                    tint = if (draft.isNotBlank()) c.onAccent else c.text3
                )
            }
        } else {
            Row(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon("lock", size = 16.dp, tint = c.text3)
                Spacer(Modifier.width(7.dp))
                Text("尚未连接 WhatsApp。连接后才能真实发送。", color = c.text2, fontSize = 12.sp, modifier = Modifier.weight(1f))
                DsTextButton("去连接", { store.navigate(Screen.Link) }, fontSize = 12)
            }
        }
    }

    if (editTarget != null) {
        AlertDialog(
            onDismissRequest = { editTargetId = null },
            title = { Text("编辑消息") },
            text = {
                Column {
                    Text("只会修改你发出的文本消息；新正文会发送给 WhatsApp。", color = c.text2, fontSize = 12.5.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(editText, { editText = it }, Modifier.fillMaxWidth(), placeholder = { Text("新的消息正文") }, maxLines = 5)
                }
            },
            confirmButton = {
                TextButton({
                    val text = editText.trim()
                    if (text.isNotEmpty() && text != editTarget.text) manager.editMessage(chatJid, editTarget.id, text)
                    editTargetId = null
                }, enabled = editText.trim().isNotEmpty() && editText.trim() != editTarget.text) { Text("保存并编辑") }
            },
            dismissButton = { TextButton({ editTargetId = null }) { Text("取消") } }
        )
    }
    if (revokeTarget != null) {
        AlertDialog(
            onDismissRequest = { revokeTargetId = null },
            title = { Text("撤回这条消息？") },
            text = { Text("这会向对方撤回你在当前会话中发送的这条消息。撤回后的消息在对面显示为已删除；本机可保留原文供查看。") },
            confirmButton = {
                TextButton({ manager.revokeMessage(chatJid, revokeTarget.id); revokeTargetId = null }) { Text("撤回", color = c.danger) }
            },
            dismissButton = { TextButton({ revokeTargetId = null }) { Text("取消") } }
        )
    }
    if (showPoll) {
        val parsedOptions = pollOptionsText.lines().map { it.trim() }.filter { it.isNotBlank() }.distinct()
        AlertDialog(
            onDismissRequest = { showPoll = false },
            title = { Text("发起投票") },
            text = {
                Column {
                    OutlinedTextField(pollQuestion, { pollQuestion = it }, Modifier.fillMaxWidth(), placeholder = { Text("投票问题") }, maxLines = 2)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(pollOptionsText, { pollOptionsText = it }, Modifier.fillMaxWidth(), placeholder = { Text("每行一个选项，至少 2 个") }, maxLines = 6)
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("允许多选", color = c.text2, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        DsButton(if (pollMultiple) "多选：开" else "单选", { pollMultiple = !pollMultiple }, kind = ButtonKind.Soft, small = true)
                    }
                    if (parsedOptions.size !in 2..12) Text("请填写 2 到 12 个不同选项", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp))
                }
            },
            confirmButton = {
                TextButton({
                    manager.sendPoll(chatJid, pollQuestion, parsedOptions, pollMultiple)
                    showPoll = false; pollQuestion = ""; pollOptionsText = ""; pollMultiple = false
                }, enabled = pollQuestion.trim().isNotEmpty() && parsedOptions.size in 2..12) { Text("发送投票") }
            },
            dismissButton = { TextButton({ showPoll = false }) { Text("取消") } }
        )
    }
    if (showQuickReplies) {
        AlertDialog(
            onDismissRequest = { showQuickReplies = false },
            title = { Text("常用语") },
            text = {
                Column {
                    Text("点按一条插入当前草稿；可自定义、删除或恢复默认。", color = c.text2, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Column(Modifier.fillMaxWidth().heightIn(max = 250.dp).verticalScroll(rememberScrollState())) {
                        quickReplies.forEachIndexed { index, reply ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    reply, color = c.text, fontSize = 14.sp, lineHeight = 20.sp,
                                    modifier = Modifier.weight(1f).pressClickable(scaleDown = 0.99f, onClick = {
                                        draft = reply
                                        WuppLocalTools.setDraft(context, chatJid, reply)
                                        showQuickReplies = false
                                    }).padding(vertical = 9.dp)
                                )
                                DsIconButton("delete", "删除常用语", {
                                    val next = quickReplies.filterIndexed { i, _ -> i != index }
                                    WuppLocalTools.saveQuickReplies(context, next)
                                    quickReplies = next
                                }, size = 34.dp, iconSize = 17.dp, tint = c.text3)
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(newQuickReply, { newQuickReply = it }, Modifier.fillMaxWidth(), placeholder = { Text("添加新的常用语") }, maxLines = 2)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        DsButton("添加", {
                            val text = newQuickReply.trim()
                            if (text.isNotEmpty()) {
                                val next = (quickReplies + text).distinct()
                                WuppLocalTools.saveQuickReplies(context, next)
                                quickReplies = next
                                newQuickReply = ""
                            }
                        }, kind = ButtonKind.Primary, icon = "plus", small = true, enabled = newQuickReply.isNotBlank())
                        DsButton("恢复默认", {
                            WuppLocalTools.resetQuickReplies(context)
                            quickReplies = WuppLocalTools.getQuickReplies(context)
                        }, kind = ButtonKind.Soft, small = true)
                    }
                }
            },
            confirmButton = { TextButton({ showQuickReplies = false }) { Text("关闭") } }
        )
    }
}

@Composable
private fun WuppPollContent(m: WuppMessage, onVote: (List<String>) -> Unit) {
    val c = dsColors
    val mine = m.pollVotes["me"].orEmpty()
    var draft by remember(m.id, mine) { mutableStateOf(mine.toSet()) }
    val totalVoters = m.pollVotes.count { it.value.isNotEmpty() }
    Column(Modifier.widthIn(min = 220.dp)) {
        Text(m.text.ifBlank { "投票" }, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 21.sp)
        Spacer(Modifier.height(5.dp))
        for (option in m.pollOptions) {
            val count = m.pollVotes.values.count { option in it }
            val percent = if (totalVoters > 0) count * 100 / totalVoters else 0
            val chosen = if (m.pollSelectable) option in draft else option in mine
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(9.dp))
                    .background(if (chosen) c.accent.copy(alpha = .16f) else c.field.copy(alpha = .55f))
                    .pressClickable(scaleDown = 0.99f, onClick = {
                        if (m.pollSelectable) draft = if (option in draft) draft - option else draft + option
                        else onVote(if (mine == listOf(option)) emptyList() else listOf(option))
                    }).padding(horizontal = 8.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(option, color = c.text, fontSize = 13.sp, modifier = Modifier.weight(1f))
                if (count > 0) Text("$count · $percent%", color = c.text2, fontSize = 11.sp)
            }
        }
        if (m.pollSelectable) {
            Spacer(Modifier.height(5.dp))
            DsButton("提交投票", { onVote(draft.toList()) }, kind = ButtonKind.Soft, small = true)
        }
        if (totalVoters > 0) Text("$totalVoters 人已投票 · ${if (m.pollSelectable) "多选" else "单选"}", color = c.text3, fontSize = 10.5.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
