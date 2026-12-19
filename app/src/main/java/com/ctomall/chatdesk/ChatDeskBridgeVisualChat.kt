package com.ctomall.chatdesk

import android.graphics.BitmapFactory
import android.Manifest
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.media.MediaRecorder
import android.media.MediaPlayer
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun visualBridgeTime(timestamp: Long): String {
    if (timestamp <= 0L) return "--:--"
    return SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()).format(Date(timestamp))
}

private fun visualDayLabel(timestamp: Long): String =
    SimpleDateFormat("M月d日", Locale.getDefault()).format(Date(if (timestamp > 0L) timestamp else System.currentTimeMillis()))

private fun visualStatusLabel(status: String): String = when (status.uppercase()) {
    "SENDING" -> "发送中…"
    "SENT" -> "已发送"
    "DELIVERED" -> "已送达"
    "READ" -> "已读"
    "PLAYED" -> "已播放"
    "FAILED" -> "发送失败"
    else -> status
}

private fun visualBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0))
    bytes >= 1024L -> String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private fun visualPrepareImage(context: android.content.Context, uri: Uri): File? {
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

private fun openBridgeDocument(context: android.content.Context, line: ChatDeskLine, store: ChatDeskStore) {
    val file = File(line.mediaPath)
    if (line.mediaPath.isBlank() || !file.isFile) { store.showToast("文件尚未下载"); return }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, line.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = ClipData.newRawUri("ChatDesk document", uri)
        }
        context.startActivity(intent)
    } catch (e: Exception) {
        store.showToast("无法打开此文件：${e.message ?: "没有可用应用"}")
    }
}

private fun openBridgeLocation(context: android.content.Context, line: ChatDeskLine, store: ChatDeskStore) {
    val lat = line.latitude
    val lng = line.longitude
    if (lat == 0.0 && lng == 0.0) { store.showToast("这条位置消息没有坐标"); return }
    val label = Uri.encode(line.locationName.ifBlank { "位置" })
    try {
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($label)")
        context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        store.showToast("没有可用的地图应用")
    }
}

private fun openBridgeContactDialer(context: android.content.Context, line: ChatDeskLine, store: ChatDeskStore) {
    val phone = line.contactPhone
    if (phone.isBlank()) { store.showToast("这条联系人消息没有电话号码"); return }
    try {
        val uri = Uri.parse("tel:${Uri.encode(phone)}")
        context.startActivity(Intent(Intent.ACTION_DIAL, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        store.showToast("没有可用的拨号应用")
    }
}

private data class PickedContact(val name: String, val phone: String)

private fun readPickedContact(context: android.content.Context, uri: Uri): PickedContact? {
    val resolver = context.contentResolver
    var name = ""
    var contactId = ""
    resolver.query(uri, arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            name = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts.DISPLAY_NAME)).orEmpty()
            contactId = cursor.getString(cursor.getColumnIndexOrThrow(ContactsContract.Contacts._ID)).orEmpty()
        }
    }
    if (name.isBlank()) return null
    var phone = ""
    if (contactId.isNotBlank()) {
        runCatching {
            resolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
                arrayOf(contactId), null
            )?.use { cursor -> if (cursor.moveToFirst()) phone = cursor.getString(0).orEmpty() }
        }
    }
    return PickedContact(name.trim(), phone.trim())
}

private data class VisualDocument(val file: File, val name: String, val mime: String)

private data class VoiceRecording(val recorder: MediaRecorder, val file: File, val startedAt: Long)

@Suppress("DEPRECATION")
private fun beginVoiceRecording(context: android.content.Context): VoiceRecording? {
    val dir = File(context.cacheDir, "chatdesk_out").apply { mkdirs() }
    val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
    val recorder = MediaRecorder()
    return try {
        recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioSamplingRate(44100)
        recorder.setAudioEncodingBitRate(96000)
        recorder.setOutputFile(file.absolutePath)
        recorder.prepare()
        recorder.start()
        VoiceRecording(recorder, file, System.currentTimeMillis())
    } catch (_: Exception) {
        runCatching { recorder.release() }
        runCatching { file.delete() }
        null
    }
}

private fun visualPrepareDocument(context: android.content.Context, uri: Uri): VisualDocument? {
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
    return VisualDocument(file, name, mime)
}

private fun visualVideoDurationSeconds(file: File): Int {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(file.absolutePath)
        val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        ((ms + 999L) / 1000L).toInt().coerceAtLeast(1)
    } catch (_: Exception) { 1 } finally { runCatching { retriever.release() } }
}

@Composable
private fun VisualAudioContent(c: DsColors, line: ChatDeskLine, mine: Boolean, textColor: Color, metaColor: Color, onPlayed: () -> Unit, pendingHint: String? = null) {
    val path = line.mediaPath
    val hasFile = path.isNotBlank() && File(path).isFile
    var playing by remember(path) { mutableStateOf(false) }
    var failed by remember(path) { mutableStateOf(false) }
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    DisposableEffect(path) {
        onDispose { runCatching { player?.release() }; player = null }
    }
    val toggle: () -> Unit = {
        if (hasFile) {
            if (playing) {
                runCatching { player?.pause() }
                playing = false
            } else {
                try {
                    val mp = player ?: MediaPlayer().also {
                        it.setDataSource(path)
                        it.prepare()
                        it.setOnCompletionListener { done -> playing = false; runCatching { done.seekTo(0) }; onPlayed() }
                        it.setOnErrorListener { _, _, _ -> playing = false; failed = true; true }
                        player = it
                    }
                    mp.start()
                    playing = true
                    failed = false
                } catch (_: Exception) {
                    runCatching { player?.release() }
                    player = null
                    playing = false
                    failed = true
                }
            }
        }
    }
    val label = if (line.durationSeconds > 0) "语音消息 ${bridgeAudioDuration(line.durationSeconds)}" else line.text.ifBlank { "[语音/音频]" }
    val hint = when {
        failed -> "无法播放此音频"
        hasFile && playing -> "正在播放 · 点按停止"
        hasFile -> "点按播放"
        else -> pendingHint ?: "尚未下载"
    }
    val cardModifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp)
    Row(
        if (hasFile) cardModifier.pressClickable(scaleDown = 0.985f, onClick = toggle) else cardModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
            AppIcon("mic", size = 18.dp, tint = c.accentInk)
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(label, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hint, color = metaColor, fontSize = 10.5.sp, maxLines = 1)
        }
        if (hasFile) {
            Text(if (playing) "停止" else "播放", color = c.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun VisualBridgeBubble(
    c: DsColors, line: ChatDeskLine, onTap: () -> Unit, onOpenDocument: (ChatDeskLine) -> Unit,
    onOpenLocation: (ChatDeskLine) -> Unit, onOpenContact: (ChatDeskLine) -> Unit, onAudioPlayed: (ChatDeskLine) -> Unit,
    mediaUi: BridgeMediaUi?, onDownloadMedia: (ChatDeskLine) -> Unit,
    onPollOption: (ChatDeskLine, String) -> Unit = { _, _ -> },
    hideMedia: Boolean = false
) {
    val mine = line.fromMe
    val shape = RoundedCornerShape(17.dp, 17.dp, if (mine) 4.dp else 17.dp, if (mine) 17.dp else 4.dp)
    val bubbleBg = if (mine) c.bubbleMe else c.bubbleThem
    val textColor = if (mine) c.bubbleMeInk else c.text
    val metaColor = if (mine) c.bubbleMeInk.copy(alpha = .58f) else c.text3
    Row(Modifier.fillMaxWidth().padding(vertical = 1.dp), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier.widthIn(max = 300.dp).shadow(1.dp, shape, clip = false).clip(shape).background(bubbleBg)
                .pressClickable(scaleDown = 0.985f, onClick = onTap)
        ) {
            Column(Modifier.padding(start = 11.dp, end = 11.dp, top = 8.dp)) {
                if (!mine && line.senderName.isNotBlank()) Text(line.senderName, color = c.accentInk, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 2.dp))
                if (line.quotedId.isNotBlank() && !line.deleted) {
                    Column(
                        Modifier.fillMaxWidth().padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp))
                            .background(c.field.copy(alpha = .55f)).padding(horizontal = 7.dp, vertical = 5.dp)
                    ) {
                        Text("引用回复", color = c.accentInk, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                        Text(line.quotedText.ifBlank { "消息" }, color = metaColor, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (line.deleted) {
                    Text("此消息已撤回", color = textColor.copy(alpha = .62f), fontSize = 14.sp, lineHeight = 21.sp)
                } else if (hideMedia && line.msgType.uppercase() in setOf("IMAGE", "STICKER", "VIDEO", "AUDIO")) {
                    Text("媒体已隐藏（本机影音可见度设置）", color = textColor, fontSize = 14.sp, lineHeight = 21.sp)
                } else if (line.msgType.uppercase() == "IMAGE" && line.mediaPath.isNotBlank() && File(line.mediaPath).isFile) {
                    val file = File(line.mediaPath)
                    val bitmap = remember(line.mediaPath, file.length()) {
                        if (file.isFile) runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull() else null
                    }
                    if (bitmap != null) {
                        Image(bitmap, contentDescription = "图片消息", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(14.dp)))
                        if (line.text.isNotBlank() && line.text != "[图片]") { Spacer(Modifier.height(4.dp)); Text(line.text, color = textColor, fontSize = 15.sp, lineHeight = 21.sp) }
                    } else Text(line.text.ifBlank { "[图片]" }, color = textColor, fontSize = 15.sp, lineHeight = 21.sp)
                } else if (line.msgType.uppercase() == "STICKER") {
                    val stickerPath = line.mediaPath
                    val stickerFile = File(stickerPath)
                    val sticker = remember(stickerPath, stickerFile.length()) {
                        if (stickerPath.isNotBlank() && stickerFile.isFile) runCatching { BitmapFactory.decodeFile(stickerPath)?.asImageBitmap() }.getOrNull() else null
                    }
                    if (sticker != null) {
                        Image(sticker, contentDescription = "贴纸", contentScale = ContentScale.Fit, modifier = Modifier.widthIn(max = 140.dp).heightIn(max = 140.dp).clip(RoundedCornerShape(12.dp)))
                    } else Text(line.text.ifBlank { "[贴纸]" }, color = textColor, fontSize = 15.sp, lineHeight = 21.sp)
                } else if (line.msgType.uppercase() == "LOCATION") {
                    val hasCoords = line.latitude != 0.0 || line.longitude != 0.0
                    val locBase = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp)
                    Column(if (hasCoords) locBase.pressClickable(scaleDown = 0.985f, onClick = { onOpenLocation(line) }) else locBase) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
                                AppIcon("pin", size = 18.dp, tint = c.accentInk)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.locationName.ifBlank { "位置" }, color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (line.locationAddress.isNotBlank()) Text(line.locationAddress, color = metaColor, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (hasCoords) Text(String.format(Locale.ROOT, "%.6f, %.6f", line.latitude, line.longitude), color = metaColor, fontSize = 10.sp, maxLines = 1)
                            }
                            if (hasCoords) Text("地图", color = c.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                        }
                        Text(if (hasCoords) "点按在地图中查看" else "无坐标信息", color = metaColor, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                } else if (line.msgType.uppercase() == "CONTACT") {
                    val canDial = line.contactPhone.isNotBlank()
                    val contactBase = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp)
                    Column(if (canDial) contactBase.pressClickable(scaleDown = 0.985f, onClick = { onOpenContact(line) }) else contactBase) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
                                AppIcon("person", size = 18.dp, tint = c.accentInk)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.contactName.ifBlank { "联系人" }, color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (canDial) Text(line.contactPhone, color = metaColor, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (canDial) Text("拨号", color = c.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                        }
                        Text(if (canDial) "点按打开拨号盘（不会自动拨出）" else "仅显示联系人名称", color = metaColor, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                } else if (line.msgType.uppercase() == "POLL") {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
                                AppIcon("poll", size = 18.dp, tint = c.accentInk)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.pollQuestion.ifBlank { "投票" }, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(if (line.pollSelectable > 1) "多选 · 最多 ${line.pollSelectable} 项" else "单选", color = metaColor, fontSize = 10.5.sp, maxLines = 1)
                            }
                        }
                        if (line.pollOptions.isNotEmpty()) {
                            Spacer(Modifier.height(5.dp))
                            line.pollOptions.forEachIndexed { index, option ->
                                val votes = line.pollVoteCounts.getOrNull(index)
                                val chosen = option in line.pollMyVotes
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .pressClickable(scaleDown = 0.985f, onClick = { onPollOption(line, option) })
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(19.dp).clip(CircleShape).background(if (mine) c.surface.copy(alpha = .8f) else c.surface), contentAlignment = Alignment.Center) {
                                        Text(if (chosen) "✓" else "${index + 1}", color = c.accentInk, fontSize = 9.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(6.dp))
                                    Text(option, color = textColor, fontSize = 13.5.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    if (votes != null) Text("$votes", color = metaColor, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                                }
                            }
                        }
                        Text(
                            when {
                                line.pollSelectable > 1 && line.pollMyVotes.isNotEmpty() -> "已投票 · 点按选项可改票"
                                line.pollSelectable > 1 -> "点按选项选择，最多 ${line.pollSelectable} 项"
                                line.pollMyVotes.isNotEmpty() -> "已投票 · 点按选项可改票"
                                else -> "点按选项投票"
                            },
                            color = metaColor, fontSize = 10.sp, modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                } else if (line.msgType.uppercase() == "DOCUMENT") {
                    val docReady = line.mediaPath.isNotBlank() && File(line.mediaPath).isFile
                    val docBase = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp)
                    Column(if (docReady) docBase.pressClickable(scaleDown = 0.985f, onClick = { onOpenDocument(line) }) else docBase) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
                                AppIcon("doc", size = 19.dp, tint = c.accentInk)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(line.fileName.ifBlank { "文件" }, color = textColor, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${visualBytes(line.fileSize)} · ${line.mimeType.ifBlank { "application/octet-stream" }}", color = metaColor, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (docReady) Text("打开", color = c.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                        }
                        if (line.text.isNotBlank() && !line.text.startsWith("[文件]")) { Spacer(Modifier.height(4.dp)); Text(line.text, color = textColor, fontSize = 15.sp, lineHeight = 21.sp) }
                        Text(if (docReady) "已下载 · 点按用其他应用打开" else mediaUi?.message?.takeIf { it.isNotBlank() } ?: "尚未下载", color = metaColor, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                } else if (line.msgType.uppercase() == "AUDIO") {
                    VisualAudioContent(c, line, mine, textColor, metaColor, onPlayed = { onAudioPlayed(line) }, pendingHint = mediaUi?.takeIf { it.state != BridgeMediaState.READY }?.message)
                } else if (line.msgType.uppercase() == "VIDEO" && line.mediaPath.isNotBlank() && File(line.mediaPath).isFile) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.field.copy(alpha = if (mine) .55f else .85f)).padding(8.dp).pressClickable(scaleDown = 0.985f, onClick = { onOpenDocument(line) })) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(if (mine) c.surface.copy(alpha = .8f) else c.accentSoft), contentAlignment = Alignment.Center) {
                                AppIcon("video", size = 19.dp, tint = c.accentInk)
                            }
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (line.durationSeconds > 0) "视频 ${bridgeAudioDuration(line.durationSeconds)}" else line.text.ifBlank { "[视频]" }, color = textColor, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${visualBytes(File(line.mediaPath).length())} · ${line.mimeType.ifBlank { "video/mp4" }}", color = metaColor, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Text("播放", color = c.accentInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
                        }
                        if (line.text.isNotBlank() && !line.text.startsWith("[视频]")) { Spacer(Modifier.height(4.dp)); Text(line.text, color = textColor, fontSize = 15.sp, lineHeight = 21.sp) }
                        Text("点按用其他应用播放", color = metaColor, fontSize = 10.sp, modifier = Modifier.padding(top = 3.dp))
                    }
                } else {
                    Text(line.text, color = textColor, fontSize = 15.sp, lineHeight = 21.sp)
                }
                if (!line.deleted && mediaUi != null && mediaUi.state != BridgeMediaState.READY) {
                    Spacer(Modifier.height(5.dp))
                    VisualMediaActionBar(c, mediaUi, textColor, metaColor) { onDownloadMedia(line) }
                }
                if (line.reaction.isNotBlank()) Text(line.reaction, color = textColor, fontSize = 17.sp, modifier = Modifier.padding(top = 2.dp))
            }
            Row(
                Modifier.fillMaxWidth().padding(start = 11.dp, end = 8.dp, bottom = 5.dp, top = 2.dp),
                horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically
            ) {
                Text(visualBridgeTime(line.timestamp), color = metaColor, fontSize = 10.sp, maxLines = 1, modifier = Modifier.padding(end = 3.dp))
                if (line.edited && !line.deleted) Text("已编辑 · ", color = metaColor, fontSize = 10.sp, maxLines = 1)
                if (mine) Text(visualStatusLabel(line.status), color = metaColor, fontSize = 10.sp, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun VisualMediaActionBar(c: DsColors, ui: BridgeMediaUi, textColor: Color, metaColor: Color, onDownload: () -> Unit) {
    when (ui.state) {
        BridgeMediaState.CHECKING, BridgeMediaState.DOWNLOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
            if (ui.state == BridgeMediaState.DOWNLOADING) {
                CircularProgressIndicator(Modifier.size(13.dp), color = c.accentInk, strokeWidth = 1.5.dp)
                Spacer(Modifier.width(6.dp))
            }
            Text(ui.message, color = textColor.copy(alpha = .74f), fontSize = 11.sp, lineHeight = 15.sp)
        }
        BridgeMediaState.UNAVAILABLE -> Text(ui.message, color = textColor.copy(alpha = .78f), fontSize = 11.sp, lineHeight = 16.sp)
        BridgeMediaState.FAILED -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(ui.message, color = textColor.copy(alpha = .84f), fontSize = 11.sp, lineHeight = 15.sp, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Spacer(Modifier.width(6.dp))
            DsButton(ui.actionLabel.ifBlank { "重试" }, onDownload, kind = ButtonKind.Primary, icon = "refresh", small = true)
        }
        BridgeMediaState.DOWNLOADABLE -> Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            DsButton(ui.actionLabel.ifBlank { "下载" }, onDownload, kind = ButtonKind.Primary, icon = "download", small = true)
            if (ui.sizeLabel.isNotBlank()) {
                Spacer(Modifier.width(7.dp))
                Text(ui.sizeLabel, color = metaColor, fontSize = 10.5.sp, maxLines = 1)
            }
        }
        else -> Unit
    }
}

@Composable
fun ChatDeskBridgeStyledChatDetailScreen(store: ChatDeskStore, chatJid: String, suppliedManager: ChatDeskBridgeManager? = null) {
    val c = dsColors
    val context = LocalContext.current
    val manager = suppliedManager ?: remember(context) { ChatDeskBridgeManager.get(context.applicationContext) }
    val state = manager.state
    val cache = manager.cache
    val chatKey = ChatDeskBridgeCacheOps.canonical(cache, chatJid)
    val lines = cache.messages[chatKey].orEmpty().sortedBy { it.timestamp }
    val pendingMediaIds = lines.filter {
        it.msgType.uppercase() in ChatDeskMediaPolicy.TYPES && !it.fromMe && !it.deleted && it.mediaPath.isBlank() && !it.id.startsWith("local-")
    }.map { it.id }
    LaunchedEffect(chatKey, pendingMediaIds) { manager.refreshMediaAvailability(chatKey, pendingMediaIds) }
    val connected = state.phase == "connected"
    val name = manager.threadName(chatJid)
    val avatarColors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    val avatar = avatarColors[(chatJid.hashCode() and Int.MAX_VALUE) % avatarColors.size]
    var draft by rememberSaveable(chatJid) {
        mutableStateOf(manager.cache.drafts[ChatDeskBridgeCacheOps.canonical(manager.cache, chatJid)].orEmpty())
    }
    var lastTypingAt by remember { mutableStateOf(0L) }
    var actionTargetId by remember { mutableStateOf<String?>(null) }
    var editTargetId by remember { mutableStateOf<String?>(null) }
    var editText by remember { mutableStateOf("") }
    var revokeTargetId by remember { mutableStateOf<String?>(null) }
    var showMenu by remember { mutableStateOf(false) }
    var showOriginalMenu by remember { mutableStateOf(false) }
    var showChatSearch by remember { mutableStateOf(false) }
    var searchText by remember { mutableStateOf("") }
    var confirmPeerBlock by remember { mutableStateOf(false) }
    var showComposerEmoji by remember { mutableStateOf(false) }
    var showComposerReplies by remember { mutableStateOf(false) }
    var showAttachmentPanel by remember { mutableStateOf(false) }
    var pendingAttachment by remember { mutableStateOf<ChatDeskPendingAttachment?>(null) }
    var showPollDialog by remember { mutableStateOf(false) }
    var pollQuestion by remember { mutableStateOf("") }
    var pollOptionsText by remember { mutableStateOf("") }
    var pollMultiple by remember { mutableStateOf(false) }
    var pollVoteTargetId by remember { mutableStateOf<String?>(null) }
    var pollVoteSelected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var confirmChatClear by remember { mutableStateOf<String?>(null) }
    var quotedTargetId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(showMenu, chatKey, connected) {
        if (showMenu && connected) manager.refreshBlockState(chatKey)
    }
    var recording by remember { mutableStateOf<VoiceRecording?>(null) }
    val activeRecording by rememberUpdatedState(recording)
    val latestDraft by rememberUpdatedState(draft)
    DisposableEffect(Unit) {
        onDispose {
            activeRecording?.let { runCatching { it.recorder.stop() }; runCatching { it.recorder.release() }; runCatching { it.file.delete() } }
        }
    }
    DisposableEffect(chatJid) {
        manager.setActiveChat(chatJid)
        onDispose { manager.saveDraft(chatJid, latestDraft); manager.clearActiveChat(chatJid) }
    }
    val actionTarget = actionTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val editTarget = editTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val revokeTarget = revokeTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    val scope = rememberCoroutineScope()
    val attachmentSession = remember(chatJid) { AttachmentSession(cache.ownJid, chatJid) }
    fun acceptsAttachment() = attachmentSession.accepts(manager.cache.ownJid, chatJid)
    val latestPending by rememberUpdatedState(pendingAttachment)
    var cameraPath by rememberSaveable(chatJid) { mutableStateOf("") }
    var screenActive by remember(chatJid) { mutableStateOf(true) }
    DisposableEffect(chatJid) { onDispose {
        screenActive = false
        attachmentSession.close()
        (latestPending as? ChatDeskPendingAttachment.Media)?.let { discardStagedAttachment(context.cacheDir, it.path) }
    } }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { captured ->
        val file = cameraPath.takeIf { it.isNotBlank() }?.let { File(it) }
        cameraPath = ""
        if (!captured || !acceptsAttachment() || file?.isFile != true || file.length() == 0L) {
            file?.let { discardStagedAttachment(context.cacheDir, it.path) }
        } else {
            pendingAttachment = ChatDeskPendingAttachment.Media("IMAGE", file.absolutePath, file.name, "image/jpeg", file.length(), 0, draft.trim())
        }
    }
    val launchCamera: () -> Unit = {
        if (!connected) store.showToast("请先连接 WhatsApp，草稿已保留")
        else {
            val dir = File(context.cacheDir, "chatdesk_out").apply { mkdirs() }
            val file = File.createTempFile("camera_", ".jpg", dir)
            cameraPath = file.absolutePath
            runCatching {
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                cameraPicker.launch(uri)
            }.onFailure {
                file.delete(); cameraPath = ""
                store.showToast("无法打开相机，未发送任何内容")
            }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(chatJid, lines.size) {
        delay(60)
        if (lines.isNotEmpty()) listState.animateScrollToItem(lines.size)
    }
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            val mime = context.contentResolver.getType(uri) ?: "image/jpeg"
            scope.launch {
                val file = withContext(Dispatchers.IO) { runCatching { visualPrepareImage(context, uri) }.getOrNull() }
                if (!acceptsAttachment()) file?.let { discardStagedAttachment(context.cacheDir, it.path) }
                else if (file == null) store.showToast("无法读取所选图片，尚未发送")
                else pendingAttachment = ChatDeskPendingAttachment.Media("IMAGE", file.absolutePath, file.name, mime, file.length(), 0, caption)
            }
        }
    }
    val documentPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { visualPrepareDocument(context, uri) }.getOrNull() }
                if (!acceptsAttachment()) picked?.let { discardStagedAttachment(context.cacheDir, it.file.path) }
                else if (picked == null) store.showToast("无法读取所选文件，尚未发送")
                else pendingAttachment = ChatDeskPendingAttachment.Media("DOCUMENT", picked.file.absolutePath, picked.name, picked.mime, picked.file.length(), 0, caption)
            }
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { visualPrepareDocument(context, uri) }.getOrNull() }
                if (!acceptsAttachment()) {
                    picked?.let { discardStagedAttachment(context.cacheDir, it.file.path) }
                } else if (picked == null) {
                    store.showToast("无法读取所选视频，尚未发送")
                } else {
                    val duration = withContext(Dispatchers.IO) { visualVideoDurationSeconds(picked.file) }
                    if (acceptsAttachment()) pendingAttachment = ChatDeskPendingAttachment.Media("VIDEO", picked.file.absolutePath, picked.name, picked.mime, picked.file.length(), duration, caption)
                    else discardStagedAttachment(context.cacheDir, picked.file.path)
                }
            }
        }
    }
    val videoOrImagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val caption = draft.trim()
            val owningAccount = manager.cache.ownJid
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { visualPrepareDocument(context, uri) }.getOrNull() }
                if (!acceptsAttachment() || manager.cache.ownJid != owningAccount) {
                    picked?.let { discardStagedAttachment(context.cacheDir, it.file.path) }
                } else if (picked == null) store.showToast("无法读取所选媒体，尚未发送")
                else {
                    val kind = if (picked.mime.startsWith("video/")) "VIDEO" else "IMAGE"
                    val duration = if (kind == "VIDEO") withContext(Dispatchers.IO) { visualVideoDurationSeconds(picked.file) } else 0
                    if (acceptsAttachment()) pendingAttachment = ChatDeskPendingAttachment.Media(kind, picked.file.absolutePath, picked.name, picked.mime, picked.file.length(), duration, caption)
                    else discardStagedAttachment(context.cacheDir, picked.file.path)
                }
            }
        }
    }
    val beginRecording: () -> Unit = {
        val session = runCatching { beginVoiceRecording(context) }.getOrNull()
        if (session == null) store.showToast("无法开始录音，请检查麦克风是否可用")
        else { recording = session; store.showToast("正在录音，再次点击麦克风发送") }
    }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!acceptsAttachment()) Unit
        else if (granted && manager.state.phase == "connected") beginRecording() else store.showToast("需要麦克风权限且已连接才能录音")
    }
    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickContact()) { uri ->
        if (uri != null) {
            scope.launch {
                val picked = withContext(Dispatchers.IO) { runCatching { readPickedContact(context, uri) }.getOrNull() }
                if (!acceptsAttachment()) Unit
                else if (picked == null) store.showToast("无法读取所选联系人，未发送名片")
                else pendingAttachment = ChatDeskPendingAttachment.Contact(picked.name, picked.phone)
            }
        }
    }
    val finishLocation: (Location?) -> Unit = { loc ->
        if (!acceptsAttachment()) Unit
        else if (loc == null) store.showToast("暂时无法获取当前位置，请确认系统定位已开启并稍后重试")
        else pendingAttachment = ChatDeskPendingAttachment.Location(loc.latitude, loc.longitude, loc.time, if (loc.hasAccuracy()) loc.accuracy.toDouble() else null)
    }
    val requestCurrentLocation: () -> Unit = {
        try {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            val candidates = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            val last = candidates.maxByOrNull { it.time }
            var requested = false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                val provider = when {
                    fine && lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                    lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                    else -> null
                }
                if (provider != null) {
                    requested = true
                    lm.getCurrentLocation(provider, null, context.mainExecutor) { loc -> finishLocation(loc ?: last) }
                }
            }
            if (!requested) finishLocation(last)
        } catch (_: SecurityException) {
            finishLocation(null)
        } catch (_: Exception) {
            finishLocation(null)
        }
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true || result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (!acceptsAttachment()) Unit
        else if (granted) requestCurrentLocation() else store.showToast("需要定位权限才能发送当前位置")
    }
    val sendCurrentLocation: () -> Unit = {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) requestCurrentLocation()
        else locationPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    val onAttachAction: (BridgeAttachAction) -> Unit = { action ->
        showAttachmentPanel = false
        when (action) {
            BridgeAttachAction.Camera -> launchCamera()
            BridgeAttachAction.Gallery -> runCatching { videoOrImagePicker.launch(arrayOf("image/*", "video/*")) }.onFailure { store.showToast("无法打开相册") }
            BridgeAttachAction.Catalog -> store.showToast("商品目录尚未接入，不会发送示例商品")
            BridgeAttachAction.QuickReply -> showComposerReplies = true
            BridgeAttachAction.Image -> runCatching { imagePicker.launch(arrayOf("image/*")) }.onFailure { store.showToast("无法打开图片选择器") }
            BridgeAttachAction.Video -> runCatching { videoPicker.launch(arrayOf("video/*")) }.onFailure { store.showToast("无法打开视频选择器") }
            BridgeAttachAction.File -> runCatching { documentPicker.launch(arrayOf("*/*")) }.onFailure { store.showToast("无法打开文件选择器") }
            BridgeAttachAction.Location -> sendCurrentLocation()
            BridgeAttachAction.Contact -> runCatching { contactPicker.launch(null) }.onFailure { store.showToast("无法打开系统联系人选择器") }
            BridgeAttachAction.Poll -> showPollDialog = true
        }
    }
    val confirmPendingAttachment: () -> Unit = {
        val pending = pendingAttachment
        if (pending != null) {
            val reason = if (!acceptsAttachment()) "会话或账号已变化，未发送" else ChatDeskAttachmentPolicy.blockReason(pending, manager.state.phase == "connected")
            if (reason != null) {
                store.showToast(reason)
            } else {
                val accepted = when (pending) {
                    is ChatDeskPendingAttachment.Media -> {
                        val result = when (pending.kind.uppercase()) {
                            "IMAGE" -> manager.sendImage(chatJid, pending.path, pending.caption, pending.mimeType)
                            "VIDEO" -> manager.sendVideo(chatJid, pending.path, pending.caption, pending.mimeType, pending.durationSeconds)
                            else -> manager.sendDocument(chatJid, pending.path, pending.name, pending.mimeType, pending.caption)
                        }
                        if (result) draft = ""
                        result
                    }
                    is ChatDeskPendingAttachment.Contact -> {
                        manager.sendContact(chatJid, pending.name, pending.phone)
                    }
                    is ChatDeskPendingAttachment.Location -> manager.sendLocation(chatJid, pending.latitude, pending.longitude, "我的位置")
                }
                if (accepted) pendingAttachment = null
            }
        }
    }
    LaunchedEffect(connected) {
        if (!connected) {
            showAttachmentPanel = false
            (pendingAttachment as? ChatDeskPendingAttachment.Media)?.let { discardStagedAttachment(context.cacheDir, it.path) }
            pendingAttachment = null
        }
    }
    fun submit() {
        if (manager.state.phase != "connected") {
            store.showToast("尚未连接 WhatsApp，草稿已保留")
            return
        }
        val active = recording
        if (active != null) {
            recording = null
            val duration = ((System.currentTimeMillis() - active.startedAt + 500L) / 1000L).toInt().coerceAtLeast(1)
            val stopped = runCatching { active.recorder.stop() }.isSuccess
            runCatching { active.recorder.release() }
            if (!stopped || !active.file.isFile || active.file.length() <= 0L) {
                runCatching { active.file.delete() }
                store.showToast("录音失败，未发送")
            } else manager.sendAudio(chatJid, active.file.absolutePath, duration)
            return
        }
        val text = draft.trim()
        if (text.isNotEmpty()) {
            val quoted = quotedTargetId
            val sent = if (quoted != null) manager.sendTextQuoted(chatJid, text, quoted) else manager.sendText(chatJid, text)
            if (sent) { draft = ""; quotedTargetId = null }
        }
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) beginRecording()
        else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }
    val typingStates = manager.chatPresence.values.filter { it.chatJid == chatKey }
    val peerRecording = typingStates.any { it.state.contains("recording") }
    val peerTyping = typingStates.any { it.state.contains("composing") }
    ChatPageShell(
        header = {
            ChatPageHeader(
                avatar = avatar, initials = name.take(2).uppercase(), name = name,
                icon = if (chatJid.endsWith("@g.us")) "users" else null,
                status = if (connected) {
                    when { peerRecording -> "对方正在录音…"; peerTyping -> "对方正在输入…"; else -> "自有协议桥已连接" }
                } else "未连接 WhatsApp",
                onBack = { store.goBack() },
                onPeer = { store.navigate(Screen.ConversationInfo(ConversationTarget.WhatsApp(chatKey))) },
                onCall = { store.showToast("WhatsApp 通话尚未接入，不会拨打系统电话") },
                onMore = { showOriginalMenu = true },
                callDescription = "WhatsApp 通话尚未接入",
                moreContent = {
                ConversationPopupMenu(expanded = showOriginalMenu, onDismissRequest = { showOriginalMenu = false }) {
                    DropdownMenuItem(text = { Text("添加到联系人") }, onClick = { showOriginalMenu = false; manager.saveContact(chatKey) })
                    DropdownMenuItem(text = { Text("搜索") }, onClick = { showOriginalMenu = false; showChatSearch = true })
                    DropdownMenuItem(text = { Text("举报") }, onClick = { showOriginalMenu = false; manager.reportSpam(chatKey, "MessageMenu") })
                    DropdownMenuItem(text = { Text(if (cache.threads.firstOrNull { it.jid == chatKey }?.blocked == true) "解除拉黑" else "拉黑", color = c.danger) }, onClick = { showOriginalMenu = false; confirmPeerBlock = true }, enabled = !chatKey.endsWith("@g.us"))
                    DropdownMenuItem(text = { Text(if (cache.threads.firstOrNull { it.jid == chatKey }?.muted == true) "取消静音通知" else "静音通知") }, onClick = { showOriginalMenu = false; manager.performChatAction(chatKey, if (cache.threads.firstOrNull { it.jid == chatKey }?.muted == true) "unmute" else "mute") })
                    DropdownMenuItem(text = { Text("新建群组") }, onClick = { showOriginalMenu = false; showCreateGroupDialog = true })
                    DropdownMenuItem(text = { Text("更多") }, onClick = { showOriginalMenu = false; showMenu = true })
                }
                }
            )
        },
        messages = {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().background(c.chatBg).chatDots(c),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp)
        ) {
            item(key = "day") {
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.Center) {
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).background(c.dayChip).padding(horizontal = 10.dp, vertical = 5.dp)) {
                        Text(visualDayLabel(lines.lastOrNull()?.timestamp ?: System.currentTimeMillis()), color = c.text2, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            items(lines, key = { it.id }) { line ->
                val mediaKey = ChatDeskMediaPolicy.key(chatKey, line.id)
                VisualBridgeBubble(
                    c, line, onTap = { actionTargetId = line.id },
                    onOpenDocument = { openBridgeDocument(context, it, store) },
                    onOpenLocation = { openBridgeLocation(context, it, store) },
                    onOpenContact = { openBridgeContactDialer(context, it, store) },
                    onAudioPlayed = { manager.markPlayed(chatJid, it) },
                    mediaUi = ChatDeskMediaPolicy.presentation(
                        line, chatKey, line.mediaPath.isNotBlank() && File(line.mediaPath).isFile,
                        manager.mediaAvailability[mediaKey], manager.mediaTasks[mediaKey]
                    ),
                    onDownloadMedia = { manager.downloadMedia(chatKey, it) },
                    onPollOption = { target, option ->
                        if (target.pollSelectable > 1) {
                            pollVoteTargetId = target.id
                            pollVoteSelected = target.pollMyVotes.toSet()
                        } else if ("$chatKey|${target.id}" !in manager.pendingPollVotes) {
                            manager.votePoll(chatKey, target.id, listOf(option))
                        }
                    },
                    hideMedia = manager.cache.mediaVisibility[chatKey] == true
                )
            }
            if (lines.isEmpty()) item { DsEmptyState("chat", "还没有消息", "连接后输入文字发送第一条真实消息。") }
        }
        },
        composer = {
            val quotedLine = quotedTargetId?.let { id -> lines.firstOrNull { it.id == id } }
            if (quotedLine != null) {
                Row(
                    Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "引用：${quotedLine.text.take(30)}", color = c.text2, fontSize = 11.5.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                    )
                    Text(
                        "取消", color = c.accentInk, fontSize = 12.sp,
                        modifier = Modifier.pressClickable(scaleDown = 0.95f, onClick = { quotedTargetId = null }).padding(4.dp)
                    )
                }
            }
            ChatComposer(
                draft = draft, onDraftChange = {
                    draft = it
                    if (it.isNotBlank() && connected) {
                        val now = System.currentTimeMillis()
                        if (now - lastTypingAt > 2500) {
                            lastTypingAt = now
                            manager.sendChatState(chatJid, "composing")
                        }
                    }
                }, onSubmit = { submit() },
                onEmoji = { showComposerEmoji = true },
                onAttach = { if (connected) showAttachmentPanel = true else store.showToast("请先连接 WhatsApp，草稿已保留") },
                onCamera = launchCamera,
                localOnly = false, recording = recording != null
            )
        if (!connected) {
            Column(Modifier.fillMaxWidth().background(c.bg)) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(c.line))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    AppIcon("lock", size = 18.dp, tint = c.text2)
                    Spacer(Modifier.width(8.dp))
                    Text("未连接 WhatsApp，暂时不能发送", color = c.text2, fontSize = 13.sp)
                    DsTextButton("去连接", { store.navigate(Screen.Link) }, color = c.danger, fontSize = 13)
                }
            }
        }
        }
    )
    if (actionTarget != null) {
        val target = actionTarget
        AlertDialog(
            onDismissRequest = { actionTargetId = null },
            title = { Text("消息操作") },
            text = {
                Column {
                    if (target.deleted) Text("此消息已撤回。", color = c.text2, fontSize = 13.sp)
                    else {
                        Text("发送表情回应：", color = c.text2, fontSize = 12.5.sp)
                        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (emoji in listOf("👍", "❤️", "😂", "😮", "😢", "🙏")) {
                                Text(emoji, fontSize = 24.sp, modifier = Modifier.pressClickable(scaleDown = 0.85f, onClick = {
                                    manager.sendReaction(chatJid, target, if (target.reaction == emoji) "" else emoji)
                                    actionTargetId = null
                                }).padding(4.dp))
                            }
                        }
                        if (target.msgType.uppercase() == "IMAGE" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载图片", { manager.downloadImage(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.msgType.uppercase() == "AUDIO" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载语音", { manager.downloadAudio(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.msgType.uppercase() == "DOCUMENT" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载文件", { manager.downloadDocument(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.msgType.uppercase() == "VIDEO" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载视频", { manager.downloadVideo(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.msgType.uppercase() == "STICKER" && target.mediaPath.isBlank()) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("下载贴纸", { manager.downloadSticker(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "download", small = true)
                        }
                        if (target.fromMe && target.status.uppercase() == "FAILED" && !target.deleted) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("重发", { manager.retryMessage(chatJid, target); actionTargetId = null }, kind = ButtonKind.Soft, icon = "send", small = true)
                        }
                        Spacer(Modifier.height(9.dp))
                        DsButton(
                            if (target.starred) "取消星标" else "标星",
                            { manager.setStarred(chatJid, target, !target.starred); actionTargetId = null },
                            kind = ButtonKind.Soft, icon = "check", small = true,
                            enabled = connected && !target.deleted && "$chatKey|${target.id}" !in manager.pendingStars
                        )
                        if (!target.deleted && target.text.isNotBlank() && !target.id.startsWith("local-")) {
                            Spacer(Modifier.height(9.dp))
                            DsButton("引用回复", { quotedTargetId = target.id; actionTargetId = null }, kind = ButtonKind.Soft, icon = "chat", small = true)
                        }
                        if (target.fromMe) {
                            Spacer(Modifier.height(9.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                DsButton("编辑", { editText = target.text; editTargetId = target.id; actionTargetId = null }, kind = ButtonKind.Soft, icon = "pencil", small = true, enabled = target.msgType.equals("TEXT", ignoreCase = true) && target.id.isNotBlank() && !target.id.startsWith("local-"))
                                DsButton("撤回", { revokeTargetId = target.id; actionTargetId = null }, kind = ButtonKind.Soft, icon = "delete", small = true, enabled = target.id.isNotBlank() && !target.id.startsWith("local-"))
                            }
                        } else Text("对方的消息可以发送表情回应；图片可点按下载。", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(top = 8.dp))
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
            text = { OutlinedTextField(editText, { editText = it }, Modifier.fillMaxWidth(), placeholder = { Text("新的消息正文") }, maxLines = 5, shape = RoundedCornerShape(14.dp)) },
            confirmButton = { TextButton({ manager.editMessage(chatJid, target, editText); editTargetId = null }, enabled = editText.trim().isNotEmpty()) { Text("保存并编辑") } },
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
    if (confirmPeerBlock) AlertDialog(
        onDismissRequest = { confirmPeerBlock = false }, title = { Text("确认 WhatsApp 隐私操作") },
        text = { Text("对象：$name\n将按当前状态提交拉黑或解除拉黑；成功回执后才更新，不是本机标记。") },
        confirmButton = { TextButton({ confirmPeerBlock = false; manager.performBlockAction(chatKey, cache.threads.firstOrNull { it.jid == chatKey }?.blocked != true) }) { Text("确认") } },
        dismissButton = { TextButton({ confirmPeerBlock = false }) { Text("取消") } }
    )
    if (showChatSearch) AlertDialog(
        onDismissRequest = { showChatSearch = false }, title = { Text("搜索聊天内容") },
        text = { Column(Modifier.width(260.dp).heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            OutlinedTextField(searchText, { searchText = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("搜索已缓存消息") }, singleLine = true)
            val found = if (searchText.isBlank()) emptyList() else lines.filter { it.text.contains(searchText, ignoreCase = true) && !it.deleted }.take(30)
            Text(if (searchText.isBlank()) "输入关键词，搜索本机已同步消息" else "找到 ${found.size} 条（最多显示30条）", fontSize = 12.sp)
            for (line in found) Text("${visualBridgeTime(line.timestamp)}\n${line.text}", modifier = Modifier.padding(vertical = 7.dp), fontSize = 13.sp)
        } }, confirmButton = { TextButton({ showChatSearch = false }) { Text("关闭") } }
    )
    if (showComposerEmoji || showComposerReplies) {
        ConversationInsertSheet(
            emoji = showComposerEmoji, replies = store.data.settings.quickReplies,
            onInsert = { draft += it; showComposerEmoji = false; showComposerReplies = false },
            onDismiss = { showComposerEmoji = false; showComposerReplies = false }
        )
    }
    if (showMenu) {
        AlertDialog(
            onDismissRequest = { showMenu = false },
            title = { Text("会话选项") },
            text = {
                val chatThread = cache.threads.firstOrNull { it.jid == chatKey }
                val actionBusy = manager.pendingChatActions.values.any { it == chatKey }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    DsButton("连接状态", { showMenu = false; store.navigate(Screen.Link) }, kind = ButtonKind.Soft, icon = "link")
                    Spacer(Modifier.height(8.dp))
                    Text("会话管理（WhatsApp）", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
                    ChatDeskActionPolicy.options(chatThread).forEach { option ->
                        DsButton(option.label, {
                            showMenu = false
                            manager.performChatAction(chatKey, option.action)
                        }, kind = ButtonKind.Soft, icon = option.icon, enabled = connected && !actionBusy)
                        Spacer(Modifier.height(8.dp))
                    }
                    Text("清空与删除（WhatsApp）", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
                    DsButton("清空聊天记录", { showMenu = false; confirmChatClear = "clear" }, kind = ButtonKind.Soft, icon = "delete", enabled = connected && !actionBusy)
                    Spacer(Modifier.height(8.dp))
                    DsButton("删除聊天", { showMenu = false; confirmChatClear = "delete" }, kind = ButtonKind.Soft, icon = "delete", enabled = connected && !actionBusy)
                    Spacer(Modifier.height(8.dp))
                    if (actionBusy) {
                        Text("正在等待 WhatsApp 确认…", color = c.text2, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    if (!connected) {
                        Text("尚未连接 WhatsApp，会话管理与发送操作暂不可用。", color = c.text2, fontSize = 11.5.sp, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    Text("归档、置顶、静音由 WhatsApp 处理，收到成功回执后才更新本机显示；失败时保持原状态并提示原因。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(bottom = 9.dp))
                    if (chatThread != null && (chatKey.endsWith("@s.whatsapp.net") || chatKey.endsWith("@lid"))) {
                        val blockPending = manager.pendingBlockRequests.values.lastOrNull { it.chatJid == chatKey }
                        val blockOption = ChatDeskActionPolicy.blockOption(chatThread)
                        Text("隐私（WhatsApp）", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp))
                        DsButton(blockOption.label, {
                            showMenu = false
                            manager.performBlockAction(chatKey, blockOption.block)
                        }, kind = ButtonKind.Soft, icon = blockOption.icon, enabled = connected && !actionBusy && blockPending == null)
                        if (blockPending != null) {
                            Text(
                                if (blockPending.action == "query") "正在向 WhatsApp 确认拉黑状态…" else "正在等待 WhatsApp 确认…",
                                color = c.text2, fontSize = 11.5.sp, modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        Text("拉黑/解除由 WhatsApp 处理，成功回执后才更新本机；仅支持私聊会话。本机联系人页的拉黑标记不会提交到 WhatsApp。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 6.dp, bottom = 9.dp))
                    }
                    Text("发送内容", color = c.text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
                    DsButton("发送联系人名片", { showMenu = false; onAttachAction(BridgeAttachAction.Contact) }, kind = ButtonKind.Soft, icon = "person")
                    Spacer(Modifier.height(8.dp))
                    DsButton("创建投票", { showMenu = false; onAttachAction(BridgeAttachAction.Poll) }, kind = ButtonKind.Soft, icon = "poll")
                    Spacer(Modifier.height(8.dp))
                    DsButton("发送当前位置", { showMenu = false; onAttachAction(BridgeAttachAction.Location) }, kind = ButtonKind.Soft, icon = "pin")
                    Text("联系人名片通过系统联系人选择器选择，只读取所选联系人的姓名/号码。发送位置需要定位权限，可在系统设置中关闭。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 9.dp))
                }
            },
            confirmButton = { TextButton({ showMenu = false }) { Text("关闭") } }
        )
    }
    if (showPollDialog) {
        val optionCount = pollOptionsText.lines().count { it.trim().isNotEmpty() }
        AlertDialog(
            onDismissRequest = { showPollDialog = false },
            title = { Text("创建投票") },
            text = {
                Column {
                    OutlinedTextField(pollQuestion, { pollQuestion = it }, Modifier.fillMaxWidth(), placeholder = { Text("投票问题") }, maxLines = 3, shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(pollOptionsText, { pollOptionsText = it }, Modifier.fillMaxWidth(), placeholder = { Text("选项（每行一个，至少两个）") }, maxLines = 6, shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DsButton(if (pollMultiple) "多选（最多两项）" else "单选", { pollMultiple = !pollMultiple }, kind = ButtonKind.Soft, icon = if (pollMultiple) "check" else "list", small = true)
                        Spacer(Modifier.width(8.dp))
                        Text(if (pollMultiple) "允许多选，最多两项" else "每人只能选一项", color = c.text3, fontSize = 11.sp)
                    }
                    Text("发送后会向 WhatsApp 创建真实投票；可在气泡内直接点选选项投票，票数以服务器回执为准。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 8.dp))
                }
            },
            confirmButton = {
                TextButton({
                    if (manager.state.phase != "connected") {
                        store.showToast("尚未连接 WhatsApp，投票未发送")
                    } else if (acceptsAttachment() && manager.sendPoll(chatJid, pollQuestion, pollOptionsText.lines(), if (pollMultiple) 2 else 1)) {
                        showPollDialog = false
                        pollQuestion = ""
                        pollOptionsText = ""
                        pollMultiple = false
                    }
                }, enabled = pollQuestion.trim().isNotEmpty() && optionCount >= 2) { Text("发送投票") }
            },
            dismissButton = { TextButton({ showPollDialog = false }) { Text("取消") } }
        )
    }
    val pollVoteTarget = pollVoteTargetId?.let { id -> lines.firstOrNull { it.id == id } }
    if (pollVoteTarget != null && pollVoteTarget.pollSelectable > 1) {
        val limit = pollVoteTarget.pollSelectable
        AlertDialog(
            onDismissRequest = { pollVoteTargetId = null },
            title = { Text("参与投票") },
            text = {
                Column {
                    Text(pollVoteTarget.pollQuestion.ifBlank { "投票" }, color = c.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(6.dp))
                    Text("多选 · 最多 $limit 项", color = c.text3, fontSize = 11.5.sp)
                    Spacer(Modifier.height(6.dp))
                    pollVoteTarget.pollOptions.forEach { option ->
                        val checked = option in pollVoteSelected
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .pressClickable(scaleDown = 0.985f, onClick = {
                                    pollVoteSelected = if (checked) pollVoteSelected - option
                                    else if (pollVoteSelected.size < limit) pollVoteSelected + option
                                    else pollVoteSelected
                                }).padding(vertical = 9.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (checked) "✓" else "○", color = c.accentInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            Text(option, color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                        }
                    }
                }
            },
            confirmButton = {
                val voteKey = "$chatKey|${pollVoteTarget.id}"
                TextButton(onClick = {
                    if (pollVoteSelected.isNotEmpty()) {
                        manager.votePoll(chatKey, pollVoteTarget.id, pollVoteSelected.toList())
                        pollVoteTargetId = null
                    }
                }, enabled = pollVoteSelected.isNotEmpty() && voteKey !in manager.pendingPollVotes) { Text("提交投票") }
            },
            dismissButton = { TextButton({ pollVoteTargetId = null }) { Text("取消") } }
        )
    }
    if (showAttachmentPanel && connected) {
        BridgeAttachmentPanel(recipientName = name, onDismiss = { showAttachmentPanel = false }, onAction = onAttachAction)
    }
    if (showCreateGroupDialog) {
        GroupCreateDialog(manager, "", onDismiss = { showCreateGroupDialog = false })
    }
    confirmChatClear?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmChatClear = null },
            title = { Text(if (action == "clear") "清空聊天记录？" else "删除聊天？") },
            text = { Text(if (action == "clear") "会向 WhatsApp 提交清空此聊天的操作；成功回执后才清除本机显示，不会删除设备上的其他文件。" else "会向 WhatsApp 提交删除此聊天的操作；成功后本机列表移除该会话与缓存消息。") },
            confirmButton = { TextButton({ val target = action; confirmChatClear = null; manager.performChatAction(chatKey, target) }) { Text(if (action == "clear") "清空" else "删除", color = c.danger) } },
            dismissButton = { TextButton({ confirmChatClear = null }) { Text("取消") } }
        )
    }
    pendingAttachment?.let { pending ->
        BridgeSendConfirmDialog(
            recipientName = name, pending = pending,
            onDismiss = {
                (pendingAttachment as? ChatDeskPendingAttachment.Media)?.let { discardStagedAttachment(context.cacheDir, it.path) }
                pendingAttachment = null
            }, onConfirm = confirmPendingAttachment
        )
    }
}
