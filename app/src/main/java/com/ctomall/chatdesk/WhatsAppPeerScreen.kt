package com.ctomall.chatdesk

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Prototype contact hierarchy; all displayed identity and searchable messages are bridge-owned. */
@Composable
fun WhatsAppPeerScreen(store: ChatDeskStore, target: ConversationTarget.WhatsApp, suppliedManager: ChatDeskBridgeManager? = null) {
    val c = dsColors
    val context = LocalContext.current
    val manager = suppliedManager ?: ChatDeskBridgeManager.get(context.applicationContext)
    // Bind this route to the account that opened it, not whichever account is active at click time.
    val account = remember(target.jid) { manager.cache.ownJid }
    var accountChanged by remember(target.jid) { mutableStateOf(false) }
    val sameAccount = !accountChanged && manager.cache.ownJid == account
    val jid = ChatDeskBridgeCacheOps.canonical(manager.cache, target.jid)
    val thread = if (sameAccount) manager.cache.threads.firstOrNull { it.jid == jid } else null
    val group = jid.endsWith("@g.us")
    val privatePeer = jid.endsWith("@s.whatsapp.net") || jid.endsWith("@lid")
    val name = if (sameAccount) manager.threadName(jid) else "账号已变化"
    val identifier = if (jid.endsWith("@s.whatsapp.net")) "+" + jid.substringBefore('@') else jid
    val groupDetails = if (sameAccount) manager.groupInfo[jid] else null
    val peerDetails = if (sameAccount) manager.peerInfo[jid] else null
    val presenceDetails = if (sameAccount) manager.peerPresence[jid] else null
    val avatarPath = if (sameAccount) manager.avatarPaths[jid] else null
    var confirmBlock by remember(target.jid) { mutableStateOf<Boolean?>(null) }
    var searchOpen by remember(target.jid) { mutableStateOf(false) }
    var query by remember(target.jid) { mutableStateOf("") }
    var notice by remember(target.jid) { mutableStateOf<String?>(null) }
    var showContactMenu by remember(target.jid) { mutableStateOf(false) }
    var showCreateGroupDialog by remember(target.jid) { mutableStateOf(false) }
    var showAddToGroupDialog by remember(target.jid) { mutableStateOf(false) }
    var confirmLeaveGroup by remember(target.jid) { mutableStateOf(false) }
    var showLabelsDialog by remember(target.jid) { mutableStateOf(false) }
    var newLabelName by remember(target.jid) { mutableStateOf("") }
    var showNoteDialog by remember(target.jid) { mutableStateOf(false) }
    var noteDraft by remember(target.jid) { mutableStateOf("") }
    var selectedGroupMember by remember(target.jid) { mutableStateOf<String?>(null) }
    var showEphemeralDialog by remember(target.jid) { mutableStateOf(false) }
    val chatBusy = manager.pendingChatActions.values.any { it == jid }
    val blockBusy = manager.pendingBlockRequests.values.any { it.chatJid == jid }
    val canAct = sameAccount && account.isNotBlank() && manager.state.connected
    fun accountStillMatches(): Boolean = !accountChanged && manager.cache.ownJid == account
    fun unavailable(feature: String) { notice = "$feature 尚未接入，未执行任何操作。" }
    fun shareContact() {
        if (!accountStillMatches()) return
        val share = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "$name\n$identifier")
        }
        runCatching { context.startActivity(Intent.createChooser(share, "分享当前联系人标识")) }
            .onFailure { Toast.makeText(context, "无法打开系统分享选择器", Toast.LENGTH_SHORT).show() }
    }

    LaunchedEffect(manager.cache.ownJid) {
        if (manager.cache.ownJid != account) {
            accountChanged = true
            confirmBlock = null
            searchOpen = false
            query = ""
            notice = null
            showContactMenu = false
        }
    }
    LaunchedEffect(jid, sameAccount, manager.state.connected) {
        if (sameAccount && account.isNotBlank() && privatePeer) manager.refreshBlockState(jid)
        if (sameAccount && account.isNotBlank() && group && manager.state.connected) {
            manager.refreshGroupInfo(jid)
            manager.fetchAvatar(jid)
        }
        if (sameAccount && account.isNotBlank() && privatePeer && manager.state.connected) {
            manager.fetchPeerInfo(jid)
            manager.subscribePresence(jid)
            manager.fetchAvatar(jid)
        }
    }

    Column(Modifier.fillMaxSize().background(c.bg)) {
        DsTopBar("", onBack = { store.goBack() }, actions = {
            if (sameAccount) Box {
                DsIconButton("more", "资料选项", { showContactMenu = true }, size = 44.dp)
                ConversationPopupMenu(expanded = showContactMenu, onDismissRequest = { showContactMenu = false }) {
                    DropdownMenuItem(text = { Text("分享名片") }, onClick = {
                        showContactMenu = false
                        shareContact()
                    })
                    DropdownMenuItem(text = { Text("搜索聊天内容") }, onClick = {
                        showContactMenu = false
                        query = ""
                        searchOpen = true
                    })
                    DropdownMenuItem(
                        text = { Text(if (thread?.blocked == true) "解除拉黑" else "拉黑", color = c.danger) },
                        enabled = privatePeer && canAct && !blockBusy,
                        onClick = {
                            showContactMenu = false
                            if (accountStillMatches()) confirmBlock = thread?.blocked != true
                        }
                    )
                    DropdownMenuItem(text = { Text("举报", color = c.danger) }, onClick = {
                        showContactMenu = false
                        if (accountStillMatches()) manager.reportSpam(jid, "ContactInfo")
                    })
                }
            }
        })
        if (!sameAccount) {
            Text("账号已变化，请返回聊天列表后重新打开资料。", color = c.text2, modifier = Modifier.padding(20.dp))
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 22.dp)) {
                Column(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 7.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!avatarPath.isNullOrBlank() && java.io.File(avatarPath).isFile) {
                        val bitmap = remember(avatarPath) { android.graphics.BitmapFactory.decodeFile(avatarPath)?.asImageBitmap() }
                        if (bitmap != null) {
                            Image(bitmap = bitmap, contentDescription = name, contentScale = ContentScale.Crop, modifier = Modifier.size(104.dp).clip(CircleShape))
                        } else {
                            DsAvatar("blue", initials = name.take(2), name = name, icon = if (group) "users" else "person", size = 104.dp)
                        }
                    } else {
                        DsAvatar("blue", initials = name.take(2), name = name, icon = if (group) "users" else "person", size = 104.dp)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(name, color = c.text, fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(2.dp))
                    Text(identifier, color = c.text2, fontSize = 15.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(8.dp))
                    DsChip(if (group) "WhatsApp 群组" else if (privatePeer) "WhatsApp 联系人" else "WhatsApp 标识")
                    if (privatePeer) {
                        if (peerDetails?.about?.isNotBlank() == true) {
                            Spacer(Modifier.height(6.dp))
                            Text("个性签名：${peerDetails.about}", color = c.text2, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        if (peerDetails?.verifiedName?.isNotBlank() == true) {
                            Spacer(Modifier.height(4.dp))
                            Text("企业认证：${peerDetails.verifiedName}", color = c.text2, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                        presenceDetails?.let { p ->
                            val label = when {
                                p.status == "available" -> "在线"
                                p.status == "unavailable" && p.lastSeen > 0 -> "最后上线 " + java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date(p.lastSeen))
                                p.status == "unavailable" -> "离线"
                                p.status.isBlank() -> ""
                                else -> p.status
                            }
                            if (label.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(label, color = c.text3, fontSize = 12.sp)
                            }
                        }
                    }
                    Row(Modifier.padding(top = 17.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        PeerRoundAction("share", "分享") { shareContact() }
                        PeerRoundAction("search", "搜索") {
                            if (accountStillMatches()) { query = ""; searchOpen = true }
                        }
                    }
                }
                PeerDetailRow(
                    "list", "添加到列表",
                    manager.labels.filter { "${it.id}|$jid" in manager.labelMemberships }.joinToString("、") { it.name }.ifBlank { null }
                ) {
                    manager.refreshLabels()
                    showLabelsDialog = true
                }
                PeerDetailRow(
                    "pencil", "添加备注",
                    manager.cache.localNotes[jid].orEmpty().takeIf { it.isNotBlank() }?.let { "本机备注：${it.take(24)}" } ?: "仅保存在本机 · 不写入 WhatsApp"
                ) {
                    noteDraft = manager.cache.localNotes[jid].orEmpty()
                    showNoteDialog = true
                }
                Spacer(Modifier.height(4.dp))
                PeerDetailRow("user-plus", "添加到联系人", null) {
                    if (accountStillMatches()) manager.saveContact(jid)
                }
                Spacer(Modifier.height(4.dp))
                PeerDetailRow(
                    "bell", "通知",
                    if (thread?.muted == true) "已静音 · 点按取消静音" else if (chatBusy) "等待 WhatsApp 响应" else "点按静音此会话",
                    enabled = canAct && !chatBusy
                ) {
                    if (accountStillMatches()) manager.performChatAction(jid, if (thread?.muted == true) "unmute" else "mute")
                }
                PeerDetailRow(
                    "image", "影音内容可见度",
                    if (manager.cache.mediaVisibility[jid] == true) "本机设置：已隐藏媒体预览" else "本机设置：显示媒体预览"
                ) {
                    manager.setMediaHidden(jid, manager.cache.mediaVisibility[jid] != true)
                }
                val ephemeralSeconds = manager.ephemeralByChat[jid]
                PeerDetailRow(
                    "clock", "消失消息",
                    when {
                        jid in manager.pendingEphemeral -> "等待 WhatsApp 确认…"
                        ephemeralSeconds != null -> "已确认：${ephemeralLabel(ephemeralSeconds)} · 点按更改"
                        else -> "未读取当前值 · 点按设置"
                    },
                    enabled = canAct && jid !in manager.pendingEphemeral
                ) { showEphemeralDialog = true }
                PeerDetailRow(
                    "lock", if (thread?.locked == true) "取消聊天锁定" else "聊天锁定",
                    if (chatBusy) "等待 WhatsApp 响应" else if (thread?.locked == true) "已由 WhatsApp 锁定" else null,
                    enabled = canAct && !chatBusy
                ) {
                    if (accountStillMatches()) manager.performChatAction(jid, if (thread?.locked == true) "unlock" else "lock")
                }
                Spacer(Modifier.height(4.dp))
                ChatDeskActionPolicy.options(thread).forEach { option ->
                    PeerDetailRow(option.icon, option.label, if (chatBusy) "等待 WhatsApp 响应" else null, enabled = canAct && !chatBusy) {
                        if (accountStillMatches()) manager.performChatAction(jid, option.action)
                    }
                }
                if (group) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        if (groupDetails == null) {
                            Text(
                                if (!canAct) "未连接 WhatsApp，群成员与群资料尚未读取" else "正在读取群成员与群资料…",
                                color = c.text3, fontSize = 12.5.sp, fontWeight = FontWeight.Medium
                            )
                        } else {
                            if (groupDetails.description.isNotBlank()) {
                                Text(groupDetails.description.orEmpty(), color = c.text2, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(bottom = 8.dp))
                            }
                            Text(
                                "群成员 · ${groupDetails.participantCount}",
                                color = c.text3, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp)
                            )
                            groupDetails.participants.take(80).forEach { p ->
                                val label = p.name.ifBlank { p.phone.ifBlank { p.jid } }
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                        .pressClickable(enabled = canAct, scaleDown = 0.985f, onClick = { selectedGroupMember = p.jid })
                                        .padding(vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.size(30.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
                                        Text(label.take(1).uppercase(), color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(label, color = c.text, fontSize = 13.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (p.phone.isNotBlank()) Text(p.phone, color = c.text3, fontSize = 11.sp, maxLines = 1)
                                    }
                                    if (p.role != "member") Text(if (p.role == "superadmin") "群主" else "管理员", color = c.accentInk, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                    val groupBusy = manager.pendingGroupActions.any { it.startsWith("$jid|") }
                    if (groupDetails != null) {
                        PeerDetailRow(
                            "bell", "仅管理员可发言",
                            if (groupDetails.announcement) "已开启公告模式 · 点按关闭" else "点按开启公告模式",
                            enabled = canAct && !groupBusy
                        ) {
                            manager.performGroupAction(jid, "announce", (!groupDetails.announcement).toString())
                        }
                        PeerDetailRow(
                            "lock", "仅管理员可编辑群资料",
                            if (groupDetails.locked) "已锁定 · 点按解锁" else "点按锁定群资料",
                            enabled = canAct && !groupBusy
                        ) {
                            manager.performGroupAction(jid, "locked", (!groupDetails.locked).toString())
                        }
                    }
                    PeerDetailRow("link", "群邀请链接", if (groupBusy) "等待 WhatsApp 响应" else null, enabled = canAct && !groupBusy) {
                        manager.performGroupAction(jid, "invitelink", "false")
                    }
                    PeerDetailRow("back", "退出群组", "向 WhatsApp 提交退出", danger = true, enabled = canAct && !groupBusy) {
                        confirmLeaveGroup = true
                    }
                } else {
                    Text(
                        "共同群组尚未读取，不代表没有共同群组",
                        color = c.text3, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 9.dp, bottom = 3.dp)
                    )
                    PeerDetailRow("users", "与 $name 建立群组", null) { showCreateGroupDialog = true }
                    PeerDetailRow("user-plus", "添加到群组", null) {
                        manager.refreshGroupList()
                        showAddToGroupDialog = true
                    }
                }
                Spacer(Modifier.height(4.dp))
                PeerDetailRow(
                    "block", if (thread?.blocked == true) "解除拉黑" else if (group) "拉黑群组" else "拉黑联系人",
                    if (!privatePeer) "仅支持私聊，群组操作尚未接入" else if (blockBusy) "等待 WhatsApp 响应" else null,
                    danger = true, enabled = canAct && privatePeer && !blockBusy
                ) { if (accountStillMatches()) confirmBlock = thread?.blocked != true }
                PeerDetailRow("flag", "举报", null, danger = true) {
                    if (accountStillMatches()) manager.reportSpam(jid, "ContactInfo")
                }
                Text(
                    "名称与标识来自当前账号已同步数据；联系资料与在线状态来自 WhatsApp，未返回的资料留空（不代表不存在）。头像从 WhatsApp 读取并在本机缓存显示，未返回或不可见时保留占位。分享仅打开系统选择器，由你选择目标，不会自动发送。会话操作收到 WhatsApp 成功响应后才更新。" +
                        if (!manager.state.connected) " 当前未连接，远程操作不可用。" else "",
                    color = c.text3, fontSize = 12.sp, lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
                )
            }
        }
    }
    val block = confirmBlock
    if (block != null && sameAccount) AlertDialog(
        onDismissRequest = { confirmBlock = null },
        title = { Text(if (block) "拉黑联系人？" else "解除拉黑？") },
        text = { Text("对象：$name\n$identifier\n此操作会提交给 WhatsApp，不是本机标记。") },
        confirmButton = {
            TextButton(enabled = canAct && !blockBusy, onClick = {
                confirmBlock = null
                if (accountStillMatches()) manager.performBlockAction(jid, block)
            }) { Text("确认") }
        },
        dismissButton = { TextButton({ confirmBlock = null }) { Text("取消") } }
    )
    if (searchOpen && sameAccount) {
        val lines = manager.cache.messages[jid].orEmpty()
        val matches = if (query.isBlank()) emptyList() else lines.filter { !it.deleted && it.text.contains(query.trim(), ignoreCase = true) }
        AlertDialog(
            onDismissRequest = { searchOpen = false },
            title = { Text("搜索此聊天") },
            text = {
                Column {
                    Text("仅搜索当前账号、此聊天已缓存在本机的消息文本；不搜索全量历史、附件内容或其他聊天。", color = c.text2, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("关键词") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    Text(if (query.isBlank()) "输入关键词开始搜索" else "本机缓存中匹配 ${matches.size} 条", color = c.text2, fontSize = 12.sp)
                    Column(Modifier.fillMaxWidth().heightIn(max = 280.dp).verticalScroll(rememberScrollState())) {
                        matches.forEach { line ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
                                Text(if (line.fromMe) "我" else line.senderName.ifBlank { manager.threadName(line.senderJid.ifBlank { jid }) }, color = c.text2, fontSize = 12.sp)
                                Text(line.text, color = c.text, fontSize = 14.sp)
                            }
                        }
                        if (query.isNotBlank() && matches.isEmpty()) Text("未找到匹配消息；不代表完整历史中没有。", color = c.text3, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            },
            confirmButton = { TextButton({ searchOpen = false }) { Text("关闭") } }
        )
    }
    if (notice != null && sameAccount) AlertDialog(
        onDismissRequest = { notice = null }, title = { Text("尚未接入") },
        text = { Text(notice.orEmpty()) }, confirmButton = { TextButton({ notice = null }) { Text("知道了") } }
    )
    if (showCreateGroupDialog && sameAccount) {
        GroupCreateDialog(manager, if (privatePeer) jid else "", onDismiss = { showCreateGroupDialog = false })
    }
    if (showAddToGroupDialog && sameAccount) {
        AlertDialog(
            onDismissRequest = { showAddToGroupDialog = false },
            title = { Text("添加到群组") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("选择要加入的 WhatsApp 群组", color = c.text2, fontSize = 12.5.sp)
                    Spacer(Modifier.height(8.dp))
                    if (manager.groupList.isEmpty()) Text("正在读取可加入的群组…", color = c.text3, fontSize = 13.sp)
                    manager.groupList.forEach { item ->
                        val label = item.subject.ifBlank { item.groupJid }
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .pressClickable(scaleDown = 0.985f, onClick = {
                                    manager.performGroupAction(item.groupJid, "add", jid)
                                    showAddToGroupDialog = false
                                }).padding(vertical = 10.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(label, color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.participantCount > 0) Text("${item.participantCount} 人", color = c.text3, fontSize = 11.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton({ showAddToGroupDialog = false }) { Text("关闭") } }
        )
    }
    if (confirmLeaveGroup && sameAccount) AlertDialog(
        onDismissRequest = { confirmLeaveGroup = false },
        title = { Text("退出群组？") },
        text = { Text("将向 WhatsApp 提交退出群组：$name\n退出后不会再收到该群消息。") },
        confirmButton = { TextButton({ confirmLeaveGroup = false; manager.performGroupAction(jid, "leave", "") }) { Text("退出", color = c.danger) } },
        dismissButton = { TextButton({ confirmLeaveGroup = false }) { Text("取消") } }
    )
    val selectedMember = selectedGroupMember?.let { id -> groupDetails?.participants?.firstOrNull { it.jid == id } }
    if (selectedMember != null && sameAccount) AlertDialog(
        onDismissRequest = { selectedGroupMember = null },
        title = { Text(selectedMember.name.ifBlank { selectedMember.phone.ifBlank { selectedMember.jid } }) },
        text = {
            Column {
                Text("成员管理（WhatsApp）", color = c.text2, fontSize = 12.5.sp)
                Spacer(Modifier.height(6.dp))
                if (selectedMember.role == "member") TextButton(onClick = {
                    manager.performGroupAction(jid, "promote", selectedMember.jid)
                    selectedGroupMember = null
                }) { Text("设为管理员") }
                if (selectedMember.role == "admin") TextButton(onClick = {
                    manager.performGroupAction(jid, "demote", selectedMember.jid)
                    selectedGroupMember = null
                }) { Text("取消管理员") }
                if (selectedMember.role != "superadmin") TextButton(onClick = {
                    manager.performGroupAction(jid, "remove", selectedMember.jid)
                    selectedGroupMember = null
                }) { Text("移出群组", color = c.danger) }
                Text("操作会提交给 WhatsApp，只有成功回执后才刷新群成员；非管理员操作会由服务器拒绝并提示原因。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton({ selectedGroupMember = null }) { Text("关闭") } }
    )
    if (showNoteDialog && sameAccount) AlertDialog(
        onDismissRequest = { showNoteDialog = false },
        title = { Text("本机备注") },
        text = {
            Column {
                OutlinedTextField(noteDraft, { noteDraft = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("只保存在这台设备") }, maxLines = 4)
                Spacer(Modifier.height(6.dp))
                Text("仅保存在本机 ChatDesk，不会提交到 WhatsApp；清空后保存即删除本机备注。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton({ manager.setLocalNote(jid, noteDraft); showNoteDialog = false }) { Text("保存") } },
        dismissButton = { TextButton({ showNoteDialog = false }) { Text("取消") } }
    )
    if (showLabelsDialog && sameAccount) AlertDialog(
        onDismissRequest = { showLabelsDialog = false },
        title = { Text("添加到列表") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (manager.labels.isEmpty()) Text("尚无 WhatsApp 列表，可在下方新建。", color = c.text3, fontSize = 13.sp)
                manager.labels.forEach { label ->
                    val member = "${label.id}|$jid" in manager.labelMemberships
                    val pending = "${if (member) "remove" else "add"}|${label.id}|$jid" in manager.pendingLabelActions
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .pressClickable(enabled = !pending, scaleDown = 0.985f, onClick = {
                                manager.labelAction(if (member) "remove" else "add", label.id, jid)
                            }).padding(vertical = 9.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (member) "✓" else "○", color = c.accentInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        Text(label.name, color = c.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(newLabelName, { newLabelName = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("新列表名称") }, singleLine = true, maxLines = 1)
                TextButton(onClick = {
                    val name = newLabelName.trim()
                    if (name.isNotEmpty()) {
                        manager.labelAction("create", "", "", name)
                        newLabelName = ""
                    }
                }, enabled = newLabelName.trim().isNotEmpty() && "create||" !in manager.pendingLabelActions) { Text("新建列表") }
                Text("列表保存到 WhatsApp 账号（app-state 同步）。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton({ showLabelsDialog = false }) { Text("完成") } }
    )
    if (showEphemeralDialog && sameAccount) AlertDialog(
        onDismissRequest = { showEphemeralDialog = false },
        title = { Text("消失消息") },
        text = {
            Column {
                Text(if (group) "为这个 WhatsApp 群组设置消失消息计时器。" else "为这个 WhatsApp 私聊设置消失消息计时器。", color = c.text2, fontSize = 12.5.sp)
                Spacer(Modifier.height(8.dp))
                for (seconds in listOf(0, 86400, 604800, 7776000)) {
                    Text(
                        ephemeralLabel(seconds) + if (seconds == 0) "（不自动删除）" else "",
                        color = c.text, fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().pressClickable(scaleDown = 0.98f, onClick = {
                            showEphemeralDialog = false
                            manager.setEphemeral(jid, seconds)
                        }).padding(vertical = 9.dp)
                    )
                }
                Text("选择后向 WhatsApp 提交；只有成功回执后才显示已确认值。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = { TextButton({ showEphemeralDialog = false }) { Text("取消") } }
    )
}

@Composable
internal fun GroupCreateDialog(manager: ChatDeskBridgeManager, initialParticipants: String, onDismiss: () -> Unit) {
    val c = dsColors
    var subject by remember { mutableStateOf("") }
    var participants by remember { mutableStateOf(initialParticipants) }
    val pending = "create" in manager.pendingGroupActions
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("新建群组") },
        text = {
            Column {
                OutlinedTextField(subject, { subject = it }, modifier = Modifier.fillMaxWidth(), placeholder = { Text("群名称") }, singleLine = true, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    participants, { participants = it }, modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("参与者号码或 JID（每行一个）") }, maxLines = 4
                )
                Spacer(Modifier.height(8.dp))
                Text("参与者必须是 WhatsApp 用户；创建会向 WhatsApp 提交真实请求，成功回执后才算建群完成。", color = c.text3, fontSize = 11.sp, lineHeight = 16.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                manager.createGroup(subject, participants)
                onDismiss()
            }, enabled = subject.trim().isNotEmpty() && participants.isNotBlank() && !pending) { Text("创建群组") }
        },
        dismissButton = { TextButton(onDismiss) { Text("取消") } }
    )
}

@Composable
private fun PeerRoundAction(icon: String, label: String, onClick: () -> Unit) {
    val c = dsColors
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(18.dp))
            .pressClickable(scaleDown = 0.94f, onClickLabel = label, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(c.surface2), contentAlignment = Alignment.Center) {
            AppIcon(icon, size = 22.dp, tint = c.text2)
        }
        Spacer(Modifier.height(6.dp))
        Text(label, color = c.text2, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PeerDetailRow(
    icon: String,
    label: String,
    caption: String? = null,
    danger: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = dsColors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        AppIcon(icon, size = 23.dp, tint = if (danger) c.danger else c.text2)
        Column(Modifier.weight(1f)) {
            Text(label, color = if (danger) c.danger else c.text, fontSize = 15.5.sp, fontWeight = FontWeight.Medium)
            if (caption != null) Text(caption, color = c.text2, fontSize = 12.5.sp, modifier = Modifier.padding(top = 2.dp))
        }
    }
}
