package com.ctomall.chatdesk

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Serializable
data class WuppMessage(
    val id: String,
    val chatJid: String,
    val senderJid: String = "",
    val senderName: String = "",
    val fromMe: Boolean = false,
    val timestamp: Long = 0L,
    val text: String = "",
    val msgType: String = "TEXT",
    val status: String? = null,
    val failure: String = "",
    val caption: String = "",
    val mimeType: String = "",
    val fileName: String = "",
    val mediaPath: String = "",
    val durationSec: Int = 0,
    val fileSize: Long = 0L,
    val quotedId: String = "",
    val quotedSender: String = "",
    val quotedBody: String = "",
    val editedAt: Long = 0L,
    val deleted: Boolean = false,
    val isViewOnce: Boolean = false,
    val mediaStatus: String = "",
    val mediaError: String = "",
    val editHistory: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val pollOptions: List<String> = emptyList(),
    val pollSelectable: Boolean = false,
    val pollVotes: Map<String, List<String>> = emptyMap()
)

@Serializable
data class WuppChat(
    val jid: String,
    val name: String = "",
    val altJid: String = "",
    val isGroup: Boolean = false,
    val lastMessage: String = "",
    val lastTimestamp: Long = 0L,
    val unread: Int = 0,
    val archived: Boolean = false,
    val pinned: Int = 0,
    val muted: Boolean = false
)

@Serializable
data class WuppContact(
    val jid: String,
    val altJid: String = "",
    val name: String = "",
    val about: String = "",
    val avatarPath: String = "",
    val blocked: Boolean = false
)

@Serializable
data class WuppProfile(
    val ownJid: String = "",
    val phone: String = "",
    val pushName: String = "",
    val about: String = "",
    val avatarPath: String = "",
    val username: String = ""
)

@Serializable
data class WuppParticipant(
    val jid: String,
    val phoneJid: String = "",
    val isAdmin: Boolean = false,
    val isSuperAdmin: Boolean = false
)

@Serializable
data class WuppGroup(
    val jid: String,
    val name: String = "",
    val topic: String = "",
    val description: String = "",
    val isCommunityParent: Boolean = false,
    val parentJid: String = "",
    val isDefaultSubgroup: Boolean = false,
    val isLocked: Boolean = false,
    val isAnnounce: Boolean = false,
    val participantCount: Int = 0,
    val inviteLink: String = "",
    val participants: List<WuppParticipant> = emptyList(),
    val infoFetchedAt: Long = 0L
)

@Serializable
data class WuppChannel(
    val jid: String,
    val name: String = "",
    val description: String = "",
    val muted: Boolean = false,
    val avatarPath: String = ""
)

@Serializable
data class WuppStatus(
    val id: String,
    val senderJid: String = "",
    val senderName: String = "",
    val isFromMe: Boolean = false,
    val timestamp: Long = 0L,
    val text: String = "",
    val caption: String = "",
    val msgType: String = "TEXT",
    val mimeType: String = "",
    val fileName: String = "",
    val mediaPath: String = "",
    val durationSec: Int = 0,
    val fileSize: Long = 0L,
    val mediaStatus: String = "",
    val mediaError: String = "",
    val viewed: Boolean = false,
    val reactions: Map<String, String> = emptyMap(),
    val viewers: Map<String, Long> = emptyMap()
)

@Serializable
data class WuppData(
    val selfJid: String = "",
    val chats: List<WuppChat> = emptyList(),
    val messages: Map<String, List<WuppMessage>> = emptyMap(),
    val names: Map<String, String> = emptyMap(),
    val syncType: String = "",
    val syncProgress: Int = 0,
    val syncing: Boolean = false,
    val eventCount: Long = 0,
    val lastEventAt: Long = 0L,
    val contacts: Map<String, WuppContact> = emptyMap(),
    val ownProfile: WuppProfile = WuppProfile(),
    val groups: Map<String, WuppGroup> = emptyMap(),
    val channels: Map<String, WuppChannel> = emptyMap(),
    val statuses: Map<String, WuppStatus> = emptyMap()
)

internal fun wuppNormJid(raw: String): String {
    val text = raw.trim()
    if (text.isEmpty()) return ""
    val at = text.indexOf('@')
    if (at < 0) return text
    val user = text.substring(0, at).substringBefore(':')
    return user.lowercase() + "@" + text.substring(at + 1).lowercase()
}

internal fun wuppShortJid(jid: String): String {
    val j = wuppNormJid(jid)
    if (j.endsWith("@s.whatsapp.net")) return "+" + j.substringBefore("@")
    if (j.endsWith("@lid")) return "LID …" + j.substringBefore("@").takeLast(6)
    if (j.endsWith("@g.us")) return "群组"
    if (j.endsWith("@newsletter")) return "频道"
    return j
}

private fun wuppTimestamp(raw: Long): Long = if (raw in 1..9_999_999_999L) raw * 1000L else raw
private fun wuppStatusRank(status: String?): Int = when (status?.uppercase()) {
    "SENT" -> 1
    "DELIVERED" -> 2
    "READ", "PLAYED" -> 3
    else -> 0
}

private fun wuppPreview(m: WuppMessage): String {
    val base = when (m.msgType.uppercase()) {
        "TEXT" -> m.text
        "IMAGE" -> "📷 图片"
        "VIDEO" -> "🎬 视频"
        "GIF" -> "GIF"
        "PTT", "AUDIO" -> "🎤 语音"
        "DOCUMENT" -> "📎 " + m.fileName.ifBlank { "文件" }
        "STICKER" -> "贴纸"
        "LOCATION" -> "📍 位置"
        "CONTACT", "VCARD" -> "联系人"
        "POLL" -> "📊 " + m.text.ifBlank { "投票" }
        "CALL" -> "通话"
        else -> m.text.ifBlank { m.caption }
    }
    return if (m.deleted) "已撤回的消息" else base.ifBlank { m.caption }.ifBlank { "[${m.msgType}]" }
}

private fun wuppNameFor(data: WuppData, jid: String, fallback: String): String {
    return fallback.ifBlank { data.names[jid].orEmpty() }.ifBlank { wuppShortJid(jid) }
}

private fun wuppUpsertMessage(data: WuppData, obj: JSONObject, fromHistory: Boolean): WuppData {
    val chatJid = wuppNormJid(obj.optString("chatJid"))
    val id = obj.optString("id")
    if (chatJid.isBlank() || id.isBlank()) return data
    val fromMe = obj.optBoolean("isFromMe", false)
    val senderJid = wuppNormJid(obj.optString("senderJid"))
    val timestamp = wuppTimestamp(obj.optLong("timestamp", 0L))
    val msgType = obj.optString("msgType", "TEXT").ifBlank { "TEXT" }.uppercase()
    val incoming = WuppMessage(
        id = id, chatJid = chatJid, senderJid = senderJid, senderName = obj.optString("senderName"),
        fromMe = fromMe, timestamp = timestamp, text = obj.optString("body"), msgType = msgType,
        status = if (fromMe) obj.optString("deliveryStatus", "SENT").ifBlank { "SENT" } else null,
        caption = obj.optString("caption"), mimeType = obj.optString("mimeType"),
        fileName = obj.optString("fileName"), mediaPath = obj.optString("mediaPath"),
        durationSec = obj.optInt("durationSec", 0), fileSize = obj.optLong("fileSize", 0L),
        quotedId = obj.optString("quotedId"), quotedSender = wuppNormJid(obj.optString("quotedSender")), quotedBody = obj.optString("quotedBody"),
        isViewOnce = obj.optBoolean("isViewOnce", false),
        pollOptions = obj.optJSONArray("pollOptions")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty(),
        pollSelectable = obj.optBoolean("pollSelectable", false)
    )
    val oldMessages = data.messages[chatJid].orEmpty()
    val old = oldMessages.firstOrNull { it.id == id }
    val merged = incoming.copy(
        editHistory = old?.editHistory.orEmpty(),
        editedAt = old?.editedAt ?: 0L,
        deleted = old?.deleted ?: false,
        failure = old?.failure.orEmpty(),
        mediaStatus = old?.mediaStatus.orEmpty(),
        mediaError = old?.mediaError.orEmpty(),
        status = if (fromMe) {
            val newStatus = incoming.status
            if (wuppStatusRank(old?.status) > wuppStatusRank(newStatus)) old?.status else newStatus
        } else null,
        reactions = old?.reactions ?: emptyMap(),
        pollOptions = incoming.pollOptions.ifEmpty { old?.pollOptions.orEmpty() },
        pollSelectable = incoming.pollSelectable || old?.pollSelectable == true,
        pollVotes = old?.pollVotes ?: emptyMap(),
        // A later history batch must not erase text already received live (edits can arrive first).
        text = incoming.text.ifBlank { if (fromHistory) old?.text.orEmpty() else "" },
        caption = incoming.caption.ifBlank { if (fromHistory) old?.caption.orEmpty() else "" }
    )
    val list = (oldMessages.filterNot { it.id == id } + merged).sortedBy { it.timestamp }.takeLast(800)
    val existing = data.chats.firstOrNull { it.jid == chatJid }
    val isGroup = obj.optBoolean("isGroup", chatJid.endsWith("@g.us"))
    val discoveredName = if (!fromMe) wuppNameFor(data, senderJid, obj.optString("senderName")) else ""
    val base = existing ?: WuppChat(
        jid = chatJid, isGroup = isGroup,
        name = wuppNameFor(data, chatJid, if (isGroup) "" else discoveredName.takeIf { !fromMe }.orEmpty())
    )
    val newest = list.maxByOrNull { it.timestamp } ?: merged
    val chat = base.copy(
        isGroup = isGroup || base.isGroup,
        name = base.name.ifBlank { discoveredName }.ifBlank { wuppNameFor(data, chatJid, "") },
        lastMessage = if (newest.id == merged.id) wuppPreview(merged) else wuppPreview(newest),
        lastTimestamp = maxOf(base.lastTimestamp, timestamp, newest.timestamp),
        unread = if (!fromHistory && old == null && !fromMe) base.unread + 1 else base.unread
    )
    return data.copy(
        chats = (data.chats.filterNot { it.jid == chatJid } + chat).sortedByDescending { it.lastTimestamp },
        messages = data.messages + (chatJid to list),
        eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis()
    )
}

private fun wuppFindMessage(data: WuppData, chatJidRaw: String, id: String): Pair<String, WuppMessage>? {
    val chatJid = wuppNormJid(chatJidRaw)
    val list = data.messages[chatJid].orEmpty()
    val m = list.firstOrNull { it.id == id } ?: return null
    return chatJid to m
}

private fun wuppReplaceMessage(data: WuppData, chatJid: String, message: WuppMessage): WuppData {
    val list = data.messages[chatJid].orEmpty().map { if (it.id == message.id) message else it }
    val newest = list.maxByOrNull { it.timestamp } ?: message
    val chats = data.chats.map {
        if (it.jid == chatJid) it.copy(
            lastMessage = wuppPreview(newest),
            lastTimestamp = maxOf(it.lastTimestamp, newest.timestamp)
        ) else it
    }
    return data.copy(messages = data.messages + (chatJid to list), chats = chats, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyEdit(data: WuppData, obj: JSONObject): WuppData {
    val target = obj.optString("targetMessageId")
    val found = wuppFindMessage(data, obj.optString("chatJid"), target) ?: return data
    val (chatJid, old) = found
    val newBody = obj.optString("newBody")
    if (newBody == old.text) return data
    return wuppReplaceMessage(data, chatJid, old.copy(
        editHistory = old.editHistory + old.text, text = newBody,
        editedAt = wuppTimestamp(obj.optLong("editedAt", System.currentTimeMillis()))
    ))
}

private fun wuppApplyRevoke(data: WuppData, obj: JSONObject): WuppData {
    val target = obj.optString("targetMessageId")
    val found = wuppFindMessage(data, obj.optString("chatJid"), target) ?: return data
    val (chatJid, old) = found
    if (old.deleted) return data
    return wuppReplaceMessage(data, chatJid, old.copy(deleted = true, editedAt = old.editedAt))
}

private fun wuppApplyReaction(data: WuppData, obj: JSONObject): WuppData {
    val target = obj.optString("targetMessageId")
    val found = wuppFindMessage(data, obj.optString("chatJid"), target) ?: return data
    val (chatJid, old) = found
    val emoji = obj.optString("emoji")
    val sender = wuppNormJid(obj.optString("senderJid")).ifBlank { if (obj.optBoolean("isFromMe")) data.selfJid else "" }
    val key = sender.ifBlank { "unknown" }
    val reactions = old.reactions.toMutableMap()
    if (emoji.isBlank()) reactions.remove(key) else reactions[key] = emoji
    if (reactions == old.reactions) return data
    return wuppReplaceMessage(data, chatJid, old.copy(reactions = reactions))
}

private fun wuppApplyReceipt(data: WuppData, obj: JSONObject): WuppData {
    val receipt = obj.optString("receiptType", "DELIVERED").uppercase()
    val ids = obj.optJSONArray("messageIds") ?: return data
    val chatHint = wuppNormJid(obj.optString("chatJid"))
    val messageIds = (0 until ids.length()).map { ids.optString(it) }.filter { it.isNotBlank() }.toSet()
    if (messageIds.isEmpty()) return data
    var changed = false
    val newMessages = data.messages.mapValues { (_, list) ->
        list.map { m ->
            if (m.id in messageIds && m.fromMe && (chatHint.isBlank() || m.chatJid == chatHint)) {
                // READ/PLAYED are stronger than DELIVERED; never downgrade a blue/read message.
                if (wuppStatusRank(receipt) >= wuppStatusRank(m.status ?: "SENT") && m.status != receipt) {
                    changed = true; m.copy(status = receipt)
                } else m
            } else m
        }
    }
    val viewer = (wuppNormJid(obj.optString("senderJid")).ifBlank { wuppNormJid(obj.optString("altSenderJid")) })
    val viewerTs = wuppTimestamp(obj.optLong("timestamp", System.currentTimeMillis()))
    val statusViewers = data.statuses.toMutableMap()
    var statusChanged = false
    if (chatHint == "status@broadcast" && receipt in setOf("READ", "PLAYED") && viewer.isNotBlank()) {
        for (id in messageIds) {
            val old = statusViewers[id] ?: continue
            if (!old.isFromMe) continue
            if (old.viewers[viewer] == viewerTs) continue
            statusViewers[id] = old.copy(viewers = old.viewers + (viewer to viewerTs))
            statusChanged = true
        }
    }
    if (!changed && !statusChanged) return data
    val chats = data.chats.map { c ->
        val newList = newMessages[c.jid] ?: return@map c
        if (c.lastMessage.isNotBlank() || newList.isEmpty()) c else c
    }
    return data.copy(messages = newMessages, chats = chats, statuses = statusViewers, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyContacts(data: WuppData, obj: JSONObject): WuppData {
    val arr = obj.optJSONArray("contacts") ?: return data
    val names = data.names.toMutableMap()
    val contacts = data.contacts.toMutableMap()
    for (i in 0 until arr.length()) {
        val c = arr.optJSONObject(i) ?: continue
        val jid = wuppNormJid(c.optString("jid"))
        val alt = wuppNormJid(c.optString("altJid"))
        val name = c.optString("name").trim()
        val key = jid.ifBlank { alt }
        if (key.isBlank()) continue
        val old = contacts[key] ?: contacts[alt].takeIf { alt.isNotBlank() }
        contacts[key] = (old ?: WuppContact(jid = key)).copy(
            jid = key, altJid = alt.ifBlank { old?.altJid.orEmpty() },
            name = name.ifBlank { old?.name.orEmpty() }
        )
        if (name.isNotBlank()) {
            if (jid.isNotBlank()) names[jid] = name
            if (alt.isNotBlank()) names[alt] = name
        }
    }
    val chats = data.chats.map { c ->
        val n = names[c.jid].orEmpty().ifBlank { names[c.altJid].orEmpty() }
        if (c.isGroup) c else c.copy(name = if (n.isNotBlank()) n else c.name)
    }
    return data.copy(names = names, chats = chats, contacts = contacts, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyProfile(data: WuppData, obj: JSONObject): WuppData {
    val jid = wuppNormJid(obj.optString("jid"))
    val alt = wuppNormJid(obj.optString("altJid"))
    val key = jid.ifBlank { alt }
    if (key.isBlank()) return data
    val removed = obj.optBoolean("removed", false)
    val avatar = if (removed) "" else obj.optString("avatarPath").ifBlank { data.contacts[key]?.avatarPath.orEmpty() }
    val about = if (removed) "" else obj.optString("aboutText").ifBlank { data.contacts[key]?.about.orEmpty() }
    val old = data.contacts[key] ?: data.contacts[alt].takeIf { alt.isNotBlank() }
    val contact = (old ?: WuppContact(jid = key, name = data.names[key].orEmpty())).copy(
        jid = key, altJid = alt.ifBlank { old?.altJid.orEmpty() }, avatarPath = avatar, about = about
    )
    val contacts = data.contacts + (key to contact)
    val names = data.names.toMutableMap().also { if (contact.name.isNotBlank()) it[key] = contact.name }
    val isOwn = key == data.selfJid || (alt.isNotBlank() && alt == data.selfJid)
    val profile = if (isOwn) data.ownProfile.copy(
        ownJid = data.ownProfile.ownJid.ifBlank { data.selfJid },
        avatarPath = avatar.ifBlank { data.ownProfile.avatarPath },
        about = if (avatar.isNotEmpty() || about.isNotEmpty() || removed) about else data.ownProfile.about
    ) else data.ownProfile
    return data.copy(contacts = contacts, names = names, ownProfile = profile, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyGroupsSync(data: WuppData, obj: JSONObject): WuppData {
    val arr = obj.optJSONArray("groups") ?: return data
    val groups = data.groups.toMutableMap()
    val names = data.names.toMutableMap()
    for (i in 0 until arr.length()) {
        val g = arr.optJSONObject(i) ?: continue
        val jid = wuppNormJid(g.optString("jid"))
        if (jid.isBlank()) continue
        val old = groups[jid]
        val name = g.optString("name").ifBlank { old?.name.orEmpty() }
        if (name.isNotBlank()) names[jid] = name
        groups[jid] = (old ?: WuppGroup(jid = jid)).copy(
            name = name,
            topic = g.optString("topic").ifBlank { old?.topic.orEmpty() },
            isCommunityParent = g.optBoolean("isCommunityParent", old?.isCommunityParent ?: false),
            parentJid = wuppNormJid(g.optString("parentGroupJid")).ifBlank { old?.parentJid.orEmpty() },
            isDefaultSubgroup = g.optBoolean("isDefaultSubgroup", old?.isDefaultSubgroup ?: false)
        )
    }
    val chats = data.chats.map { chat ->
        val g = groups[chat.jid] ?: return@map chat
        chat.copy(isGroup = true, name = g.name.ifBlank { chat.name })
    }
    return data.copy(groups = groups, names = names, chats = chats, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyChannelsSync(data: WuppData, obj: JSONObject): WuppData {
    val arr = obj.optJSONArray("channels") ?: return data
    val channels = data.channels.toMutableMap()
    val names = data.names.toMutableMap()
    for (i in 0 until arr.length()) {
        val ch = arr.optJSONObject(i) ?: continue
        val jid = wuppNormJid(ch.optString("jid"))
        if (jid.isBlank()) continue
        val old = channels[jid]
        val name = ch.optString("name").ifBlank { old?.name.orEmpty() }
        if (name.isNotBlank()) names[jid] = name
        channels[jid] = (old ?: WuppChannel(jid = jid)).copy(
            name = name,
            description = ch.optString("description").ifBlank { old?.description.orEmpty() },
            muted = ch.optBoolean("isMuted", old?.muted ?: false),
            avatarPath = ch.optString("avatarPath").ifBlank { old?.avatarPath.orEmpty() }
        )
    }
    return data.copy(channels = channels, names = names, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyChatMeta(data: WuppData, obj: JSONObject): WuppData {
    val kind = obj.optString("kind")
    val jid = wuppNormJid(obj.optString("jid"))
    if (jid.isBlank()) return data
    val group = data.groups[jid] ?: if (jid.endsWith("@g.us")) WuppGroup(jid = jid) else null
    return when (kind) {
        "GROUP_NAME" -> {
            val name = obj.optString("name").trim()
            if (name.isBlank() || group == null) data else {
                val names = data.names.toMutableMap().also { it[jid] = name }
                data.copy(
                    groups = data.groups + (jid to group.copy(name = name)), names = names,
                    chats = data.chats.map { if (it.jid == jid) it.copy(name = name) else it },
                    eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis()
                )
            }
        }
        "GROUP_ANNOUNCE" -> if (group == null) data else {
            val locked = obj.optBoolean("locked", false)
            data.copy(groups = data.groups + (jid to group.copy(isAnnounce = locked, isLocked = locked)), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        }
        "PIN" -> {
            val pinned = if (obj.optBoolean("pinned", false)) 1 else 0
            val old = data.chats.firstOrNull { it.jid == jid } ?: WuppChat(jid = jid, name = data.names[jid].orEmpty().ifBlank { wuppShortJid(jid) })
            data.copy(chats = (data.chats.filterNot { it.jid == jid } + old.copy(pinned = pinned)).sortedByDescending { it.lastTimestamp }, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        }
        "MUTE" -> {
            val muted = obj.optBoolean("muted", false)
            val old = data.chats.firstOrNull { it.jid == jid } ?: WuppChat(jid = jid, name = data.names[jid].orEmpty().ifBlank { wuppShortJid(jid) })
            data.copy(chats = data.chats.filterNot { it.jid == jid } + old.copy(muted = muted), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        }
        "ARCHIVE" -> {
            val archived = obj.optBoolean("archived", false)
            val old = data.chats.firstOrNull { it.jid == jid } ?: WuppChat(jid = jid, name = data.names[jid].orEmpty().ifBlank { wuppShortJid(jid) })
            data.copy(chats = data.chats.filterNot { it.jid == jid } + old.copy(archived = archived), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        }
        else -> data
    }
}

private fun wuppApplyStatus(data: WuppData, obj: JSONObject): WuppData {
    val id = obj.optString("id")
    if (id.isBlank()) return data
    val sender = wuppNormJid(obj.optString("senderJid"))
    val old = data.statuses[id]
    val name = obj.optString("senderName").ifBlank { old?.senderName.orEmpty() }
        .ifBlank { data.names[sender].orEmpty() }.ifBlank { data.contacts[sender]?.name.orEmpty() }
        .ifBlank { if (obj.optBoolean("isFromMe")) data.ownProfile.pushName.ifBlank { "我" } else wuppShortJid(sender) }
    val status = WuppStatus(
        id = id, senderJid = sender, senderName = name, isFromMe = obj.optBoolean("isFromMe", old?.isFromMe ?: false),
        timestamp = wuppTimestamp(obj.optLong("timestamp", old?.timestamp ?: 0L)),
        text = obj.optString("body").ifBlank { old?.text.orEmpty() },
        caption = obj.optString("caption").ifBlank { old?.caption.orEmpty() },
        msgType = obj.optString("msgType", "TEXT").ifBlank { "TEXT" }.uppercase(),
        mimeType = obj.optString("mimeType").ifBlank { old?.mimeType.orEmpty() },
        fileName = obj.optString("fileName").ifBlank { old?.fileName.orEmpty() },
        mediaPath = obj.optString("mediaPath").ifBlank { old?.mediaPath.orEmpty() },
        durationSec = obj.optInt("durationSec", old?.durationSec ?: 0), fileSize = obj.optLong("fileSize", old?.fileSize ?: 0L),
        mediaStatus = old?.mediaStatus.orEmpty(), mediaError = old?.mediaError.orEmpty(),
        viewed = old?.viewed ?: false, reactions = old?.reactions ?: emptyMap(), viewers = old?.viewers ?: emptyMap()
    )
    return data.copy(statuses = data.statuses + (id to status), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppApplyStatusReaction(data: WuppData, obj: JSONObject): WuppData {
    val id = obj.optString("targetMessageId").ifBlank { obj.optString("statusId") }
    val old = data.statuses[id] ?: return data
    val emoji = obj.optString("emoji")
    val key = wuppNormJid(obj.optString("senderJid")).ifBlank { if (obj.optBoolean("isFromMe")) "me" else "unknown" }
    val reactions = old.reactions.toMutableMap()
    if (emoji.isBlank()) reactions.remove(key) else reactions[key] = emoji
    if (reactions == old.reactions) return data
    return data.copy(statuses = data.statuses + (id to old.copy(reactions = reactions)), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
}

private fun wuppFindPoll(data: WuppData, pollId: String): Pair<String, WuppMessage>? {
    if (pollId.isBlank()) return null
    data.messages.entries.forEach { (chatJid, list) ->
        val m = list.firstOrNull { it.id == pollId } ?: return@forEach
        return chatJid to m
    }
    return null
}

private fun wuppApplyPollVote(data: WuppData, obj: JSONObject): WuppData {
    val pollId = obj.optString("pollId")
    val found = wuppFindPoll(data, pollId) ?: return data
    val (chatJid, old) = found
    val voter = obj.optString("voter").ifBlank { if (obj.optBoolean("isFromMe")) "me" else wuppNormJid(obj.optString("voterJid")) }
    if (voter.isBlank()) return data
    val picked = obj.optJSONArray("options")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
    val votes = old.pollVotes.toMutableMap()
    if (picked.isEmpty()) votes.remove(voter) else votes[voter] = picked
    return wuppReplaceMessage(data, chatJid, old.copy(pollVotes = votes))
}

private fun wuppApplyPollOptions(data: WuppData, obj: JSONObject): WuppData {
    val found = wuppFindPoll(data, obj.optString("pollId")) ?: return data
    val (chatJid, old) = found
    val options = obj.optJSONArray("options")?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
    if (options.isEmpty() || options == old.pollOptions) return data
    return wuppReplaceMessage(data, chatJid, old.copy(pollOptions = options))
}

private fun wuppApplyMediaStatus(data: WuppData, obj: JSONObject): WuppData {
    val msgId = obj.optString("messageId")
    val chatHint = wuppNormJid(obj.optString("chatJid"))
    val direct = if (chatHint.isBlank()) null else wuppFindMessage(data, chatHint, msgId)
    val found = direct ?: run {
        data.messages.entries.firstNotNullOfOrNull { (chatJid, list) ->
            list.firstOrNull { it.id == msgId }?.let { chatJid to it }
        }
    }
    if (found == null) {
        val old = data.statuses[msgId] ?: return data
        val next = old.copy(mediaStatus = obj.optString("status").uppercase(), mediaError = obj.optString("reason"))
        if (next == old) return data
        return data.copy(statuses = data.statuses + (msgId to next), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
    }
    val (chatJid, old) = found
    val status = obj.optString("status").uppercase()
    val next = old.copy(mediaStatus = status, mediaError = obj.optString("reason"))
    if (next == old) return data
    return wuppReplaceMessage(data, chatJid, next)
}

private fun wuppApplyMediaDownloaded(data: WuppData, obj: JSONObject): WuppData {
    val msgId = obj.optString("messageId")
    val chatHint = wuppNormJid(obj.optString("chatJid"))
    val direct = if (chatHint.isBlank()) null else wuppFindMessage(data, chatHint, msgId)
    val found = direct ?: run {
        data.messages.entries.firstNotNullOfOrNull { (chatJid, list) ->
            list.firstOrNull { it.id == msgId }?.let { chatJid to it }
        }
    }
    if (found == null) {
        val old = data.statuses[msgId] ?: return data
        val next = old.copy(
            mediaPath = obj.optString("localPath").ifBlank { old.mediaPath },
            fileSize = obj.optLong("fileSize", old.fileSize),
            mimeType = obj.optString("mimeType").ifBlank { old.mimeType },
            msgType = obj.optString("mediaType").uppercase().ifBlank { old.msgType },
            mediaStatus = "READY", mediaError = ""
        )
        if (next == old) return data
        return data.copy(statuses = data.statuses + (msgId to next), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
    }
    val (chatJid, old) = found
    val next = old.copy(
        mediaPath = obj.optString("localPath").ifBlank { old.mediaPath },
        fileSize = obj.optLong("fileSize", old.fileSize),
        mimeType = obj.optString("mimeType").ifBlank { old.mimeType },
        msgType = obj.optString("mediaType").uppercase().ifBlank { old.msgType },
        isViewOnce = old.isViewOnce || obj.optBoolean("isViewOnce", false),
        mediaStatus = "READY", mediaError = ""
    )
    if (next == old) return data
    return wuppReplaceMessage(data, chatJid, next)
}

private fun wuppApplyHistory(data: WuppData, obj: JSONObject): WuppData {
    var next = data
    val names = data.names.toMutableMap()
    obj.optJSONArray("pushnames")?.let { arr ->
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val name = p.optString("name").trim()
            if (name.isBlank()) continue
            listOf(p.optString("jid"), p.optString("altJid")).map { wuppNormJid(it) }.filter { it.isNotBlank() }.forEach { names[it] = name }
        }
    }
    obj.optJSONArray("chats")?.let { arr ->
        val chats = next.chats.associateBy { it.jid }.toMutableMap()
        for (i in 0 until arr.length()) {
            val c = arr.optJSONObject(i) ?: continue
            val jid = wuppNormJid(c.optString("jid"))
            if (jid.isBlank()) continue
            val old = chats[jid]
            val isGroup = c.optBoolean("isGroup", jid.endsWith("@g.us"))
            chats[jid] = (old ?: WuppChat(jid = jid, isGroup = isGroup)).copy(
                name = c.optString("name").ifBlank { old?.name.orEmpty() }.ifBlank { names[jid].orEmpty() }.ifBlank { wuppShortJid(jid) },
                altJid = wuppNormJid(c.optString("altJid")).ifBlank { old?.altJid.orEmpty() },
                isGroup = isGroup,
                unread = c.optInt("unreadCount", old?.unread ?: 0),
                archived = c.optBoolean("archived", old?.archived ?: false),
                pinned = c.optInt("pinned", old?.pinned ?: 0),
                muted = c.optLong("muteEndTime", 0L) > 0L,
                lastTimestamp = wuppTimestamp(c.optLong("lastTimestampMs", old?.lastTimestamp ?: 0L)),
                lastMessage = old?.lastMessage.orEmpty()
            )
        }
        next = next.copy(chats = chats.values.sortedByDescending { it.lastTimestamp }, names = names)
    }
    next = next.copy(names = names)
    obj.optJSONArray("messages")?.let { arr ->
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            next = wuppUpsertMessage(next, m, fromHistory = true)
        }
    }
    obj.optJSONArray("reactions")?.let { arr ->
        for (i in 0 until arr.length()) next = wuppApplyReaction(next, arr.optJSONObject(i) ?: continue)
    }
    obj.optJSONArray("revokes")?.let { arr ->
        for (i in 0 until arr.length()) next = wuppApplyRevoke(next, arr.optJSONObject(i) ?: continue)
    }
    // Backfill previews/timestamps for chats whose metadata arrived before or after their messages.
    val repaired = next.chats.map { chat ->
        val msgs = next.messages[chat.jid].orEmpty()
        val latest = msgs.maxByOrNull { it.timestamp }
        if (latest != null && (chat.lastMessage.isBlank() || latest.timestamp > chat.lastTimestamp)) {
            chat.copy(lastMessage = wuppPreview(latest), lastTimestamp = maxOf(chat.lastTimestamp, latest.timestamp))
        } else chat
    }.sortedByDescending { it.lastTimestamp }
    return next.copy(
        chats = if (repaired == next.chats) next.chats else repaired,
        syncType = obj.optString("syncType"), syncProgress = obj.optInt("progress", next.syncProgress),
        syncing = !obj.optBoolean("isFinal", true), eventCount = next.eventCount + 1, lastEventAt = System.currentTimeMillis()
    )
}

/** Pure conversion of the Wupp v1.1.2 event stream into read-only UI state for phase 2. */
internal fun reduceWuppData(data: WuppData, eventType: String, payloadJson: String): WuppData {
    if (eventType == "BRIDGE_LOG") return data
    val obj = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return data
    return when (eventType) {
        "CONNECTION_STATE" -> when (obj.optString("state")) {
            "CONNECTED", "PAIRED" -> {
                val own = wuppNormJid(obj.optString("ownJid"))
                val sameKind = own.substringAfter('@') == data.selfJid.substringAfter('@')
                if (own.isBlank() || data.selfJid.isBlank() || data.selfJid == own || !sameKind) {
                    // Prefer the phone-number JID when the bridge reports both a PN and a LID form.
                    val preferred = if (own.endsWith("@s.whatsapp.net")) own else data.selfJid.ifBlank { own }
                    data.copy(selfJid = preferred, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
                }
                else WuppData(selfJid = own, eventCount = 1, lastEventAt = System.currentTimeMillis())
            }
            "LOGGED_OUT" -> WuppData(eventCount = 1, lastEventAt = System.currentTimeMillis())
            else -> data
        }
        "MESSAGE_UPSERT" -> wuppUpsertMessage(data, obj, false)
        "MESSAGE_EDIT" -> wuppApplyEdit(data, obj)
        "MESSAGE_REVOKE" -> wuppApplyRevoke(data, obj)
        "MESSAGE_REACTION" -> wuppApplyReaction(data, obj)
        "POLL_VOTE" -> wuppApplyPollVote(data, obj)
        "POLL_OPTIONS" -> wuppApplyPollOptions(data, obj)
        "MEDIA_DOWNLOAD_STATUS" -> wuppApplyMediaStatus(data, obj)
        "MEDIA_DOWNLOADED" -> wuppApplyMediaDownloaded(data, obj)
        "RECEIPT" -> wuppApplyReceipt(data, obj)
        "CONTACTS_SYNC_BATCH" -> wuppApplyContacts(data, obj)
        "PROFILE_UPDATE" -> wuppApplyProfile(data, obj)
        "GROUPS_SYNC_BATCH" -> wuppApplyGroupsSync(data, obj)
        "NEWSLETTERS_SYNC_BATCH" -> wuppApplyChannelsSync(data, obj)
        "CHAT_META_UPDATE" -> wuppApplyChatMeta(data, obj)
        "STATUS_UPSERT" -> wuppApplyStatus(data, obj)
        "STATUS_REACTION" -> wuppApplyStatusReaction(data, obj)
        "HISTORY_SYNC_BATCH" -> wuppApplyHistory(data, obj)
        else -> data
    }
}

class WuppDataStore private constructor(context: Context) {
    private val app = context.applicationContext
    private val file = File(app.filesDir, "wupp_ui_cache.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    var data by mutableStateOf(load())
        private set

    private fun load(): WuppData = runCatching { json.decodeFromString<WuppData>(file.readText()) }.getOrDefault(WuppData())

    private fun save(snapshot: WuppData) {
        scope.launch { synchronized(lock) { runCatching { file.writeText(json.encodeToString(snapshot)) } } }
    }

    /** Called on the main thread by WuppBridgeManager for every non-log bridge event. */
    fun ingest(eventType: String, payloadJson: String) {
        val next = reduceWuppData(data, eventType, payloadJson)
        if (next != data) { data = next; save(next) }
    }

    fun message(chatJid: String, id: String): WuppMessage? =
        messagesOrEmpty(chatJid).firstOrNull { it.id == id }

    private fun messagesOrEmpty(chatJid: String): List<WuppMessage> = data.messages[chatJid].orEmpty()

    /** Adds an outgoing message immediately in PENDING state; the real send is done by the manager. */
    fun enqueueLocalText(chatJid: String, id: String, text: String, quotedId: String = "", quotedSender: String = "", quotedBody: String = "") {
        val payload = JSONObject()
            .put("id", id).put("chatJid", chatJid).put("isFromMe", true).put("timestamp", System.currentTimeMillis())
            .put("body", text).put("msgType", "TEXT").put("deliveryStatus", "PENDING")
            .put("quotedId", quotedId).put("quotedSender", quotedSender).put("quotedBody", quotedBody)
            .put("senderJid", data.selfJid)
        val next = wuppUpsertMessage(data, payload, false)
        if (next != data) { data = next; save(next) }
    }

    fun markOutbound(chatJid: String, id: String, status: String, error: String = "") {
        val old = message(chatJid, id) ?: return
        val next = wuppReplaceMessage(data, chatJid, old.copy(status = status, failure = error))
        data = next; save(next)
    }

    fun applyLocalEdit(chatJid: String, id: String, newText: String) {
        val next = wuppApplyEdit(data, JSONObject().put("chatJid", chatJid).put("targetMessageId", id).put("newBody", newText).put("editedAt", System.currentTimeMillis()))
        if (next != data) { data = next; save(next) }
    }

    fun applyLocalRevoke(chatJid: String, id: String) {
        val next = wuppApplyRevoke(data, JSONObject().put("chatJid", chatJid).put("targetMessageId", id))
        if (next != data) { data = next; save(next) }
    }

    fun applyLocalReaction(chatJid: String, targetId: String, emoji: String) {
        val next = wuppApplyReaction(data, JSONObject().put("chatJid", chatJid).put("targetMessageId", targetId).put("emoji", emoji).put("senderJid", data.selfJid.ifBlank { "me" }))
        if (next != data) { data = next; save(next) }
    }

    fun applyLocalPoll(chatJid: String, id: String, question: String, options: List<String>, multiple: Boolean) {
        val payload = JSONObject()
            .put("id", id).put("chatJid", chatJid).put("isFromMe", true).put("timestamp", System.currentTimeMillis())
            .put("body", question).put("msgType", "POLL").put("deliveryStatus", "SENT")
            .put("senderJid", data.selfJid).put("pollOptions", JSONArray(options)).put("pollSelectable", multiple)
        val next = wuppUpsertMessage(data, payload, false)
        if (next != data) { data = next; save(next) }
    }

    fun applyLocalPollVote(chatJid: String, pollId: String, options: List<String>) {
        val next = wuppApplyPollVote(data, JSONObject().put("chatJid", chatJid).put("pollId", pollId).put("voter", "me").put("isFromMe", true).put("options", JSONArray(options)))
        if (next != data) { data = next; save(next) }
    }

    fun enqueueLocalMedia(chatJid: String, id: String, msgType: String, mimeType: String, fileName: String, filePath: String, fileSize: Long, caption: String, quotedId: String = "", quotedSender: String = "", quotedBody: String = "") {
        val payload = JSONObject()
            .put("id", id).put("chatJid", chatJid).put("isFromMe", true).put("timestamp", System.currentTimeMillis())
            .put("body", caption).put("caption", caption).put("msgType", msgType).put("mimeType", mimeType)
            .put("fileName", fileName).put("mediaPath", filePath).put("fileSize", fileSize).put("deliveryStatus", "PENDING")
            .put("quotedId", quotedId).put("quotedSender", quotedSender).put("quotedBody", quotedBody)
            .put("senderJid", data.selfJid)
        val next = wuppUpsertMessage(data, payload, false)
        if (next != data) { data = next; save(next) }
    }

    fun markMediaStatus(chatJid: String, messageId: String, status: String, error: String = "") {
        val old = message(chatJid, messageId) ?: return
        val next = wuppReplaceMessage(data, chatJid, old.copy(mediaStatus = status, mediaError = error))
        data = next; save(next)
    }

    fun applyOwnProfile(profile: WuppProfile) {
        if (profile == data.ownProfile) return
        val next = data.copy(ownProfile = profile)
        data = next; save(next)
    }

    fun applyContactProfile(jid: String, avatarPath: String, about: String) {
        val key = wuppNormJid(jid)
        val old = data.contacts[key] ?: WuppContact(jid = key, name = data.names[key].orEmpty())
        val contact = old.copy(avatarPath = avatarPath.ifBlank { old.avatarPath }, about = about.ifBlank { old.about })
        val next = data.copy(contacts = data.contacts + (key to contact), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        data = next; save(next)
    }

    fun markBlocked(jid: String, blocked: Boolean) {
        val key = wuppNormJid(jid)
        val old = data.contacts[key] ?: WuppContact(jid = key, name = data.names[key].orEmpty())
        val next = data.copy(contacts = data.contacts + (key to old.copy(blocked = blocked)), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        data = next; save(next)
    }

    fun applyGroupInfo(group: WuppGroup) {
        val old = data.groups[group.jid]
        val merged = group.copy(
            topic = group.topic.ifBlank { old?.topic.orEmpty() },
            description = group.description.ifBlank { old?.description.orEmpty() },
            participants = group.participants.ifEmpty { old?.participants.orEmpty() },
            participantCount = if (group.participantCount > 0) group.participantCount else old?.participantCount ?: group.participants.size,
            infoFetchedAt = System.currentTimeMillis()
        )
        val names = data.names.toMutableMap().also { if (merged.name.isNotBlank()) it[group.jid] = merged.name }
        val next = data.copy(
            groups = data.groups + (group.jid to merged), names = names,
            chats = data.chats.map { if (it.jid == group.jid && merged.name.isNotBlank()) it.copy(name = merged.name) else it },
            eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis()
        )
        data = next; save(next)
    }

    fun markStatusViewed(statusId: String) {
        val old = data.statuses[statusId] ?: return
        if (old.viewed) return
        val next = data.copy(statuses = data.statuses + (statusId to old.copy(viewed = true)), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        data = next; save(next)
    }

    fun markStatusMedia(statusId: String, status: String, error: String = "") {
        val old = data.statuses[statusId] ?: return
        val next = data.copy(statuses = data.statuses + (statusId to old.copy(mediaStatus = status, mediaError = error)), eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        data = next; save(next)
    }

    fun applyChatFlags(chatJid: String, archived: Boolean? = null, pinned: Int? = null, muted: Boolean? = null) {
        val old = data.chats.firstOrNull { it.jid == chatJid } ?: return
        val next = old.copy(
            archived = archived ?: old.archived,
            pinned = pinned ?: old.pinned,
            muted = muted ?: old.muted
        )
        if (next == old) return
        val snapshot = data.copy(chats = data.chats.map { if (it.jid == chatJid) next else it }, eventCount = data.eventCount + 1, lastEventAt = System.currentTimeMillis())
        data = snapshot; save(snapshot)
    }

    /** Clears the local unread badge without sending a network read receipt. */
    fun markRead(jid: String) {
        val next = data.copy(chats = data.chats.map { if (it.jid == jid) it.copy(unread = 0) else it })
        if (next != data) { data = next; save(next) }
    }

    fun reset() {
        data = WuppData()
        scope.launch { synchronized(lock) { runCatching { file.delete() } } }
    }

    fun replaceData(next: WuppData) {
        val sanitized = next.copy(syncing = false, syncProgress = 0, syncType = "")
        data = sanitized
        save(sanitized)
    }

    companion object {
        @Volatile private var instance: WuppDataStore? = null
        fun get(context: Context): WuppDataStore = instance ?: synchronized(this) {
            instance ?: WuppDataStore(context).also { instance = it }
        }
    }
}
