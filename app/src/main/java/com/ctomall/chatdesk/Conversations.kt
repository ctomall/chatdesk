package com.ctomall.chatdesk

import android.content.ClipData
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun Conversations(store: ChatDeskStore) {
    val person = store.people.firstOrNull { it.id == store.threadId }
    var editing by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val c = dsColors
    if (person != null) {
        key(person.id) { LocalThread(store, person) { editing = true } }
    } else {
        LaunchedEffect(store.threadId) { if (store.threadId != null) store.threadId = null }
        val latest = remember(store.entries) {
            store.entries.filter { it.kind.startsWith("thread:") }.distinctBy { it.kind }
                .associateBy { it.kind.removePrefix("thread:") }
        }
        val shown = remember(store.people, latest, query) {
            val term = query.trim()
            store.people.filter { it.name.contains(term, true) || it.phone.contains(term) }
                .sortedByDescending { latest[it.id]?.time ?: 0L }
        }
        val stamp = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
        Column(Modifier.fillMaxSize()) {
            DsTopBar("会话", large = true) {
                DsButton("新建联系人", { editing = true }, kind = ButtonKind.Accent, icon = "user-plus", small = true)
            }
            Text("本机联系人 · ${store.people.size} 位", Modifier.padding(start = 20.dp, bottom = 12.dp), color = c.text2, fontSize = 13.sp)
            if (store.people.isNotEmpty()) {
                DsSearchField(query, { query = it }, Modifier.padding(horizontal = 16.dp), "搜索姓名或电话")
            }
            LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(vertical = 10.dp)) {
                if (store.people.isEmpty()) item {
                    DsEmptyState("users", "还没有联系人", "新建联系人，按人整理本机记录。\n记录不会自动发送给对方。")
                } else if (shown.isEmpty()) item {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        DsEmptyState("search", "没有匹配的联系人", "请尝试其他姓名或电话号码。")
                        DsTextButton("清空搜索", { query = "" })
                    }
                }
                items(shown, key = { it.id }) { p ->
                    val last = latest[p.id]
                    Row(Modifier.fillMaxWidth().pressClickable { store.threadId = p.id }.padding(horizontal = 18.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        DsAvatar(if (p.favorite) "gold" else "sage", name = p.name)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, Modifier.weight(1f), color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (last != null) Text(stamp.format(Date(last.time)), color = c.text2, fontSize = 12.sp)
                            }
                            Text(last?.body ?: p.phone.ifBlank { "暂无本机记录" }, color = c.text2, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
    if (editing) {
        var name by rememberSaveable { mutableStateOf(person?.name.orEmpty()) }
        var phone by rememberSaveable { mutableStateOf(person?.phone.orEmpty()) }
        var confirmDelete by remember { mutableStateOf(false) }
        if (confirmDelete && person != null) {
            AlertDialog(onDismissRequest = { confirmDelete = false }, title = { Text("删除联系人？") },
                text = { Text("将删除「${person.name}」及其全部本机会话记录，无法恢复。") },
                dismissButton = { DsTextButton("取消", { confirmDelete = false }) },
                confirmButton = { DsButton("确认删除", {
                    editing = false
                    store.deletePerson(person.id)
                    store.threadId = null
                }, kind = ButtonKind.Danger) })
            return
        }
        AlertDialog(onDismissRequest = { editing = false }, title = { Text(if (person == null) "新建本机联系人" else "编辑本机联系人") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("姓名") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("电话（可选）") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                    if (person != null) DsTextButton("删除联系人", { confirmDelete = true }, color = c.danger)
                }
            }, dismissButton = { DsTextButton("取消", { editing = false }) }, confirmButton = {
                DsButton("保存", {
                    val id = store.savePerson(name.trim(), phone.trim(), person?.id)
                    editing = false
                    if (person == null) query = ""
                    store.threadId = id
                }, enabled = name.isNotBlank(), kind = ButtonKind.Accent)
            })
    }
}

@Composable
private fun LocalThread(store: ChatDeskStore, person: Person, onEdit: () -> Unit) {
    val kind = "thread:${person.id}"
    val rows = remember(store.entries, kind) { store.entries.filter { it.kind == kind } }
    val stamp = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val scroll = rememberLazyListState()
    val c = dsColors
    val context = LocalContext.current
    var draft by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var phrases by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Entry?>(null) }
    var deleting by remember { mutableStateOf(false) }
    fun share(intent: Intent) {
        runCatching { context.startActivity(Intent.createChooser(intent, "选择分享应用与接收人")) }
            .onFailure { store.showToast("无法打开系统分享") }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            require(uri.scheme == "content")
            share(Intent(Intent.ACTION_SEND).apply {
                type = context.contentResolver.getType(uri) ?: "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("附件", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        }.onFailure { store.showToast("无法分享这个文件，请重新选择") }
    }
    fun pick(type: String) {
        runCatching { picker.launch(arrayOf(type)) }.onFailure { store.showToast("无法打开系统文件选择器") }
    }
    LaunchedEffect(rows.firstOrNull()?.id) { if (rows.isNotEmpty()) scroll.scrollToItem(0) }
    Column(Modifier.fillMaxSize().imePadding()) {
        DsTopBar(person.name, onBack = { store.threadId = null }) {
            DsIconButton("pencil", "编辑联系人", onEdit)
        }
        Text("仅在本机记录，不会发送。分享时请自行选择接收人。", Modifier.padding(horizontal = 18.dp, vertical = 6.dp), color = c.text2, fontSize = 12.sp)
        if (rows.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                DsEmptyState("chat", "暂无本机记录", "输入文字并保存，点按记录可分享或删除。", Modifier.verticalScroll(rememberScrollState()))
            }
        } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll, reverseLayout = true,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.Bottom)) {
            items(rows, key = { it.id }) { entry ->
                Box(Modifier.fillMaxWidth().padding(start = 32.dp), contentAlignment = Alignment.CenterEnd) {
                    Column(Modifier.clip(RoundedCornerShape(17.dp, 17.dp, 4.dp, 17.dp)).background(c.accentSoft)
                        .pressClickable(onClickLabel = "分享或删除记录") { selected = entry }.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(entry.body, color = c.text, fontSize = 16.sp, lineHeight = 23.sp)
                        Text(stamp.format(Date(entry.time)), Modifier.align(Alignment.End).padding(top = 4.dp), color = c.accentInk, fontSize = 11.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            DsTextButton("常用语", { phrases = true })
            Spacer(Modifier.weight(1f))
            Text("系统分享", color = c.text2, fontSize = 12.sp)
            DsIconButton("image", "选择图片并分享", { pick("image/*") })
            DsIconButton("paperclip", "选择文件并分享", { pick("*/*") })
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(draft, { draft = it }, Modifier.weight(1f), placeholder = { Text("写本机记录…") }, maxLines = 4, shape = RoundedCornerShape(20.dp))
            DsButton("保存", { store.save(kind, draft.text); draft = TextFieldValue() }, kind = ButtonKind.Accent, enabled = draft.text.isNotBlank())
        }
    }
    if (phrases) {
        val replies = store.entries.filter { it.kind == "常用语" }
        AlertDialog(onDismissRequest = { phrases = false }, title = { Text("插入常用语") }, text = {
            if (replies.isEmpty()) Text("还没有常用语，请先在常用语页面添加。")
            else LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(replies, key = { it.id }) { reply ->
                    Text(reply.body, Modifier.fillMaxWidth().pressClickable {
                        val start = draft.selection.min
                        val text = draft.text.replaceRange(start, draft.selection.max, reply.body)
                        draft = TextFieldValue(text, TextRange(start + reply.body.length))
                        phrases = false
                    }.padding(vertical = 12.dp))
                }
            }
        }, confirmButton = { DsTextButton("关闭", { phrases = false }) })
    }
    selected?.let { entry ->
        fun close() { selected = null; deleting = false }
        AlertDialog(onDismissRequest = { close() }, title = { Text(if (deleting) "删除这条本机记录？" else "本机记录") },
            text = { Column {
                Text(entry.body, maxLines = 5, overflow = TextOverflow.Ellipsis)
                if (!deleting) {
                    DsActionRow("share", "系统分享", "自行选择应用和接收人") {
                        close()
                        share(Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, entry.body) })
                    }
                    DsActionRow("delete", "删除记录", danger = true) { deleting = true }
                }
            } }, dismissButton = { DsTextButton("取消", { close() }) }, confirmButton = {
                if (deleting) DsButton("确认删除", { store.remove(entry.id); close() }, kind = ButtonKind.Danger)
            })
    }
}
