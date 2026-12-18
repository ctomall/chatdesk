package com.ctomall.chatdesk

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

private fun socialAvatarColor(jid: String): String {
    val colors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    return colors[(jid.hashCode() and Int.MAX_VALUE) % colors.size]
}

private fun socialAvatarBitmap(path: String): androidx.compose.ui.graphics.ImageBitmap? {
    if (path.isBlank()) return null
    val file = File(path)
    if (!file.isFile) return null
    return runCatching { BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap() }.getOrNull()
}

@Composable
private fun SocialAvatar(jid: String, name: String, path: String, size: Dp) {
    val c = dsColors
    val bitmap = remember(path) { socialAvatarBitmap(path) }
    if (bitmap != null) {
        Image(
            bitmap = bitmap, contentDescription = "$name 的头像", contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape).border(1.dp, c.line, CircleShape)
        )
    } else {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val initials = words.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }
        DsAvatar(socialAvatarColor(jid), initials = initials, size = size)
    }
}

@Composable
fun WuppContactsScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val data = repo.data
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val contacts = data.contacts.values.map { contact ->
        val name = contact.name.ifBlank { data.names[contact.jid].orEmpty() }.ifBlank { wuppShortJid(contact.jid) }
        contact to name
    }.filter { (contact, name) -> q.isBlank() || name.contains(q, true) || contact.about.contains(q, true) || contact.jid.contains(q, true) }
        .sortedBy { it.second.lowercase() }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("联系人", onBack = { store.goBack() }) {
            DsIconButton("refresh", "同步联系人和头像", { manager.syncContacts() })
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                DsCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val p = data.ownProfile
                        SocialAvatar(p.ownJid.ifBlank { data.selfJid }, p.pushName.ifBlank { "我的资料" }, p.avatarPath, 62.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.pushName.ifBlank { "我的 WhatsApp 资料" }, color = c.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            if (p.phone.isNotBlank() || p.ownJid.isNotBlank()) Text(p.phone.ifBlank { p.ownJid }, color = c.text2, fontSize = 12.sp)
                            if (p.about.isNotBlank()) Text(p.about, color = c.text2, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (p.username.isNotBlank()) Text("@${p.username}", color = c.accentInk, fontSize = 12.sp)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        DsButton("刷新我的资料", { manager.refreshOwnProfile() }, kind = ButtonKind.Soft, icon = "refresh", small = true, enabled = manager.state.phase == "connected")
                        DsButton("同步联系人", { manager.syncContacts() }, kind = ButtonKind.Soft, icon = "users", small = true, enabled = manager.state.phase == "connected")
                    }
                }
            }
            item {
                DsSearchField(query, { query = it }, placeholder = "搜索姓名、关于或 JID")
                Spacer(Modifier.height(2.dp))
                Text("已缓存 ${data.contacts.size} 位联系人 · 名称/关于/头像来自真实事件", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            }
            if (contacts.isEmpty()) {
                item {
                    DsEmptyState("person", if (q.isBlank()) "还没有同步到联系人" else "没有匹配的联系人", if (q.isBlank()) "连接 WhatsApp 后会自动请求同步；也可以点右上角刷新。真实第一批联系人可能稍后才到。" else "换一个关键词试试。")
                }
            } else {
                items(contacts, key = { (contact, _) -> contact.jid }) { (contact, name) ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surface)
                            .border(1.dp, c.line, RoundedCornerShape(15.dp))
                            .pressClickable(scaleDown = 0.99f, onClick = { store.navigate(Screen.WuppContactDetail(contact.jid)) })
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SocialAvatar(contact.jid, name, contact.avatarPath, 46.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(name, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(if (contact.about.isNotBlank()) contact.about else wuppShortJid(contact.jid), color = c.text2, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (contact.blocked) DsChip("已拉黑", background = c.dangerSoft, foreground = c.danger)
                        AppIcon("chevron", size = 20.dp, tint = c.text3)
                    }
                }
            }
        }
    }
}

@Composable
fun WuppContactDetailScreen(store: ChatDeskStore, jid: String) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val data = repo.data
    val contact = data.contacts[jid] ?: data.contacts.values.firstOrNull { it.jid == jid || it.altJid == jid }
    val contactJid = contact?.jid ?: jid
    val name = contact?.name?.ifBlank { null } ?: data.names[contactJid].orEmpty().ifBlank { wuppShortJid(contactJid) }
    val connected = manager.state.phase == "connected"
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("联系人资料", onBack = { store.goBack() }) {
            DsChip(if (connected) "已连接" else "未连接")
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                SocialAvatar(contactJid, name, contact?.avatarPath.orEmpty(), 104.dp)
                Spacer(Modifier.height(10.dp))
                Text(name, color = c.text, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, overflow = TextOverflow.Ellipsis, maxLines = 2)
                if (contact?.blocked == true) { Spacer(Modifier.height(5.dp)); DsChip("已拉黑", background = c.dangerSoft, foreground = c.danger) }
            }
            Spacer(Modifier.height(14.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SocialRow("WhatsApp JID", contactJid, mono = true)
                    if (!contact?.altJid.isNullOrBlank()) SocialRow("备用 JID (LID/PN)", contact!!.altJid, mono = true)
                    SocialRow("关于", contact?.about.orEmpty().ifBlank { "尚未同步到关于信息" })
                    if (contact == null) Text("还没有收到这个 JID 的同步记录。点击下方“同步联系人”后再查看。", color = c.text3, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            if (connected) {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DsButton("发消息", {
                        val chat = data.chats.firstOrNull { it.jid == contactJid } ?: data.chats.firstOrNull { it.altJid == contactJid }
                        if (chat != null) store.navigate(Screen.WuppChatDetail(chat.jid)) else store.showToast("还没有与该联系人的会话，先在手机产生消息或等历史同步")
                    }, kind = ButtonKind.Primary, icon = "chat", small = true)
                    DsButton("刷新头像", { manager.refreshAvatar(contactJid) }, kind = ButtonKind.Soft, icon = "image", small = true)
                    DsButton("同步联系人", { manager.syncContacts() }, kind = ButtonKind.Soft, icon = "refresh", small = true)
                }
                Spacer(Modifier.height(10.dp))
                DsButton(
                    if (contact?.blocked == true) "解除拉黑" else "拉黑联系人",
                    { manager.setContactBlocked(contactJid, contact?.blocked != true) },
                    Modifier.fillMaxWidth(),
                    kind = if (contact?.blocked == true) ButtonKind.Soft else ButtonKind.Danger,
                    icon = "block"
                )
                Spacer(Modifier.height(8.dp))
                Text("拉黑会向 WhatsApp 提交屏蔽操作，可能影响双向消息可见性；请谨慎操作。头像与关于来自原生同步，本机只缓存路径。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp)
            } else {
                DsEmptyState("lock", "尚未连接", "连接 WhatsApp 后才能同步联系人、头像、关于和拉黑状态。")
                DsButton("去连接", { store.navigate(Screen.Link) }, kind = ButtonKind.Primary, icon = "link")
            }
        }
    }
}

@Composable
private fun SocialRow(label: String, value: String, mono: Boolean = false) {
    Column {
        Text(label, color = dsColors.text3, fontSize = 11.sp)
        Text(value, color = dsColors.text, fontSize = 13.5.sp, lineHeight = 19.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
    }
}
