package com.ctomall.chatdesk

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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

private fun groupAvatarColor(jid: String): String {
    val colors = listOf("coral", "sage", "sky", "pink", "violet", "gold")
    return colors[(jid.hashCode() and Int.MAX_VALUE) % colors.size]
}

@Composable
private fun GroupAvatar(jid: String, name: String, path: String, size: Dp, channel: Boolean = false) {
    val bitmap = remember(path) {
        if (path.isBlank()) null else runCatching { BitmapFactory.decodeFile(File(path).absolutePath)?.asImageBitmap() }.getOrNull()
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = "$name 的头像", contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape).border(1.dp, dsColors.line, CircleShape))
    } else {
        val words = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val initials = words.take(2).joinToString("") { it.take(1).uppercase() }.ifBlank { "?" }
        DsAvatar(groupAvatarColor(jid), initials = initials, icon = if (channel) "megaphone" else "users", size = size)
    }
}

@Composable
fun WuppGroupsScreen(store: ChatDeskStore) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val data = repo.data
    val channels = data.channels.values.sortedBy { it.name.lowercase() }
    val groups = data.groups.values.sortedWith(compareByDescending<WuppGroup> { it.isCommunityParent }.thenBy { it.name.lowercase() })
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("群组与频道", onBack = { store.goBack() }) {
            DsIconButton("refresh", "同步群组和频道", { manager.syncContacts() })
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { Text("来自 GROUPS_SYNC_BATCH / NEWSLETTERS_SYNC_BATCH 的真实事件 · 只读同步（P5b）", color = c.text3, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 4.dp)) }
            if (groups.isEmpty() && channels.isEmpty()) {
                item {
                    DsEmptyState("users", "还没有同步到群组或频道", "连接 WhatsApp 后会自动请求同步；也可以点右上角刷新。只显示本人已加入的群组和已订阅的频道。")
                }
            }
            if (channels.isNotEmpty()) {
                item { DsSectionHeading("频道 · ${channels.size}", top = 8.dp, bottom = 2.dp) }
                items(channels, key = { "channel:${it.jid}" }) { ch ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(15.dp))
                            .pressClickable(scaleDown = 0.99f, onClick = { store.navigate(Screen.WuppGroupDetail(ch.jid)) }).padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GroupAvatar(ch.jid, ch.name.ifBlank { wuppShortJid(ch.jid) }, ch.avatarPath, 46.dp, channel = true)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ch.name.ifBlank { "未命名频道" }, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(ch.description.ifBlank { "频道" }, color = c.text2, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (ch.muted) { DsChip("静音", fontSize = 10); Spacer(Modifier.width(4.dp)) }
                        AppIcon("chevron", size = 20.dp, tint = c.text3)
                    }
                }
            }
            if (groups.isNotEmpty()) {
                item { DsSectionHeading("群组与社区 · ${groups.size}", top = 10.dp, bottom = 2.dp) }
                items(groups, key = { "group:${it.jid}" }) { g ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(15.dp))
                            .pressClickable(scaleDown = 0.99f, onClick = { store.navigate(Screen.WuppGroupDetail(g.jid)) }).padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GroupAvatar(g.jid, g.name.ifBlank { wuppShortJid(g.jid) }, "", 46.dp)
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(g.name.ifBlank { "未命名群组" }, color = c.text, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                                if (g.isCommunityParent) { Spacer(Modifier.width(5.dp)); DsChip("社区", fontSize = 10) }
                                if (g.isAnnounce) { Spacer(Modifier.width(5.dp)); DsChip("仅管理员发言", fontSize = 10) }
                            }
                            val sub = buildString {
                                if (g.participantCount > 0) append("${g.participantCount} 位成员")
                                if (!g.parentJid.isNullOrBlank()) { if (isNotEmpty()) append(" · "); append("所属社区 ") ; append(data.names[g.parentJid].orEmpty().ifBlank { wuppShortJid(g.parentJid) }) }
                                if (isEmpty()) append("群组")
                            }
                            Text(sub, color = c.text2, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        AppIcon("chevron", size = 20.dp, tint = c.text3)
                    }
                }
            }
        }
    }
}

@Composable
fun WuppGroupDetailScreen(store: ChatDeskStore, jid: String) {
    val c = dsColors
    val context = LocalContext.current
    val repo = remember(context) { WuppDataStore.get(context) }
    val manager = remember(context) { WuppBridgeManager.get(context) }
    val data = repo.data
    val group = data.groups[jid]
    val channel = data.channels[jid]
    val isChannel = channel != null
    val name = group?.name?.ifBlank { null } ?: channel?.name?.ifBlank { null } ?: data.names[jid].orEmpty().ifBlank { wuppShortJid(jid) }
    val connected = manager.state.phase == "connected"
    LaunchedEffect(jid, connected) {
        if (connected && !isChannel && group?.infoFetchedAt == 0L) manager.refreshGroupInfo(jid)
    }
    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("群组/频道资料", onBack = { store.goBack() }) {
            if (!isChannel && connected) DsIconButton("refresh", "刷新群资料", { manager.refreshGroupInfo(jid) })
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                GroupAvatar(jid, name, channel?.avatarPath.orEmpty(), 86.dp, channel = isChannel)
                Spacer(Modifier.height(9.dp))
                Text(name, color = c.text, fontSize = 23.sp, fontWeight = FontWeight.ExtraBold, overflow = TextOverflow.Ellipsis, maxLines = 2)
                Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    DsChip(if (isChannel) "频道" else "群组")
                    if (group?.isCommunityParent == true) DsChip("社区")
                    if (channel?.muted == true) DsChip("已静音")
                }
            }
            Spacer(Modifier.height(12.dp))
            DsCard(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailLine("JID", jid, mono = true)
                    if (isChannel) {
                        DetailLine("简介", channel!!.description.ifBlank { "频道未提供简介" })
                    } else {
                        val g = group
                        DetailLine("简介", g?.description.orEmpty().ifBlank { g?.topic.orEmpty().ifBlank { "尚未读取到群简介；已连接时打开本页会自动刷新。" } })
                        if (!g?.parentJid.isNullOrBlank()) DetailLine("所属社区", data.names[g!!.parentJid].orEmpty().ifBlank { g.parentJid } + " · " + g.parentJid, mono = true)
                        if (g != null) {
                            DetailLine("成员", "${if (g.participantCount > 0) g.participantCount else g.participants.size} 人" + if (g.isAnnounce) " · 仅管理员可发言" else "")
                            if (g.inviteLink.isNotBlank()) DetailLine("邀请链接", g.inviteLink, mono = true)
                            if (g.isLocked) DetailLine("群设置", "已锁定（仅管理员修改群资料）")
                        }
                    }
                }
            }
            if (!isChannel && group != null && group.participants.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                DsSectionHeading("群成员 · ${group.participants.size}", top = 4.dp, bottom = 4.dp)
                for (p in group.participants) {
                    val pname = data.names[p.jid].orEmpty().ifBlank { data.contacts[p.jid]?.name.orEmpty() }.ifBlank { wuppShortJid(p.phoneJid.ifBlank { p.jid }) }
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                        DsAvatar(groupAvatarColor(p.jid), initials = pname.take(2).uppercase(), size = 38.dp)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(pname, color = c.text, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.phoneJid.ifBlank { p.jid }, color = c.text3, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (p.isSuperAdmin) DsChip("群主")
                        else if (p.isAdmin) { Spacer(Modifier.width(4.dp)); DsChip("管理员") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (!isChannel && connected) {
                DsButton("刷新群资料", { manager.refreshGroupInfo(jid) }, Modifier.fillMaxWidth(), kind = ButtonKind.Soft, icon = "refresh")
                Spacer(Modifier.height(8.dp))
            }
            Text("P5b 为只读同步：群/频道资料和成员来自真实同步与原生查询；创建、改名、邀请、移出成员、退群、频道发帖等管理动作仍在后续版本。", color = c.text3, fontSize = 11.5.sp, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun DetailLine(label: String, value: String, mono: Boolean = false) {
    Column {
        Text(label, color = dsColors.text3, fontSize = 11.sp)
        Text(value, color = dsColors.text, fontSize = 13.5.sp, lineHeight = 19.sp, fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default)
    }
}
