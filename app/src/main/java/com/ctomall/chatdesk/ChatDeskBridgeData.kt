package com.ctomall.chatdesk

import com.ctomall.chatdesk.bridge.ChatDeskIncomingMessage
import com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent
import kotlinx.serialization.Serializable

@Serializable
data class ChatDeskThread(
    val jid: String,
    val name: String = "",
    val lastText: String = "",
    val lastTimestamp: Long = 0L,
    val archived: Boolean = false,
    val pinned: Int = 0,
    val unread: Int = 0
)

@Serializable
data class ChatDeskLine(
    val id: String,
    val chatJid: String,
    val senderJid: String = "",
    val senderName: String = "",
    val fromMe: Boolean = false,
    val timestamp: Long = 0L,
    val text: String = "",
    val status: String = "SENT",
    val failure: String = "",
    val reaction: String = "",
    val edited: Boolean = false,
    val deleted: Boolean = false,
    val msgType: String = "TEXT",
    val mediaPath: String = "",
    val fileName: String = "",
    val mimeType: String = "",
    val fileSize: Long = 0L
)

@Serializable
data class ChatDeskBridgeCache(
    val ownJid: String = "",
    val threads: List<ChatDeskThread> = emptyList(),
    val messages: Map<String, List<ChatDeskLine>> = emptyMap(),
    val contactNames: Map<String, String> = emptyMap()
)

/** Pure transformations for the ChatDesk-owned bridge UI cache. */
object ChatDeskBridgeCacheOps {
    fun ingest(cache: ChatDeskBridgeCache, message: ChatDeskIncomingMessage): ChatDeskBridgeCache {
        if (message.id.isBlank() || message.chatJid.isBlank()) return cache
        val existing = cache.messages[message.chatJid].orEmpty()
        if (existing.any { it.id == message.id }) return cache
        val preview = message.text.ifBlank { if (message.msgType == "TEXT") "" else bridgeMessageLabel(message.msgType) }
        val learnedName = cache.contactNames[message.senderJid].orEmpty()
        val line = ChatDeskLine(
            id = message.id, chatJid = message.chatJid, senderJid = message.senderJid,
            senderName = message.senderName.ifBlank { learnedName }, fromMe = message.fromMe, timestamp = message.timestamp,
            text = preview, status = if (message.fromMe) "SENT" else "RECEIVED",
            msgType = message.msgType
        )
        val lines = (existing + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == message.chatJid }
        val oldName = old?.name.orEmpty()
        val incomingName = message.senderName.trim()
        val knownName = cache.contactNames[message.chatJid].orEmpty().ifBlank { learnedName }
        val name = when {
            oldName.isNotBlank() && !isFallbackName(oldName) -> oldName
            incomingName.isNotBlank() -> incomingName
            knownName.isNotBlank() -> knownName
            oldName.isNotBlank() -> oldName
            else -> shortBridgeJid(message.senderJid.ifBlank { message.chatJid })
        }
        val thread = ChatDeskThread(
            jid = message.chatJid, name = name,
            lastText = preview,
            lastTimestamp = message.timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0,
            unread = (old?.unread ?: 0) + if (message.fromMe) 0 else 1
        )
        val threads = (cache.threads.filterNot { it.jid == message.chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(
            ownJid = message.ownJid.ifBlank { cache.ownJid },
            threads = threads, messages = cache.messages + (message.chatJid to lines.takeLast(800))
        )
    }

    fun appendPending(cache: ChatDeskBridgeCache, chatJid: String, text: String, localId: String, timestamp: Long): ChatDeskBridgeCache {
        val line = ChatDeskLine(id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = text, status = "SENDING", msgType = "TEXT")
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = text, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingImage(cache: ChatDeskBridgeCache, chatJid: String, localId: String, filePath: String, caption: String, timestamp: Long): ChatDeskBridgeCache {
        val preview = caption.trim().ifBlank { "[图片]" }
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = preview,
            status = "SENDING", msgType = "IMAGE", mediaPath = filePath
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = preview, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingDocument(
        cache: ChatDeskBridgeCache, chatJid: String, localId: String, filePath: String, fileName: String,
        mimeType: String, fileSize: Long, caption: String, timestamp: Long
    ): ChatDeskBridgeCache {
        val preview = caption.trim().ifBlank { "[文件] $fileName" }
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = preview,
            status = "SENDING", msgType = "DOCUMENT", mediaPath = filePath, fileName = fileName,
            mimeType = mimeType, fileSize = fileSize
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = preview, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun mark(cache: ChatDeskBridgeCache, chatJid: String, localId: String, status: String, serverId: String = "", failure: String = ""): ChatDeskBridgeCache {
        val lines = cache.messages[chatJid].orEmpty()
        if (lines.none { it.id == localId }) return cache
        val updated = lines.map { line ->
            if (line.id == localId) line.copy(id = serverId.ifBlank { line.id }, status = status, failure = failure) else line
        }
        return cache.copy(messages = cache.messages + (chatJid to updated))
    }

    private fun receiptRank(status: String): Int = when (status.uppercase()) {
        "SENDING" -> 0
        "SENT" -> 1
        "DELIVERED" -> 2
        "READ" -> 3
        "PLAYED" -> 4
        else -> -1
    }

    fun applyReceipt(cache: ChatDeskBridgeCache, chatJid: String, ids: List<String>, status: String): ChatDeskBridgeCache {
        if (ids.isEmpty() || receiptRank(status) < 0) return cache
        val wanted = ids.toSet()
        var changed = false
        val chats = if (chatJid.isNotBlank() && cache.messages.containsKey(chatJid)) listOf(chatJid) else cache.messages.keys.toList()
        val newMessages = cache.messages.toMutableMap()
        for (jid in chats) {
            val lines = newMessages[jid] ?: continue
            val updated = lines.map { line ->
                if (line.fromMe && line.id in wanted && receiptRank(status) > receiptRank(line.status)) {
                    changed = true; line.copy(status = status.uppercase())
                } else line
            }
            if (updated != lines) newMessages[jid] = updated
        }
        return if (!changed) cache else cache.copy(messages = newMessages)
    }

    private fun updateLine(cache: ChatDeskBridgeCache, chatJid: String, id: String, transform: (ChatDeskLine) -> ChatDeskLine): ChatDeskBridgeCache {
        val lines = cache.messages[chatJid] ?: return cache
        if (lines.none { it.id == id }) return cache
        return cache.copy(messages = cache.messages + (chatJid to lines.map { if (it.id == id) transform(it) else it }))
    }

    fun applyLocalReaction(cache: ChatDeskBridgeCache, chatJid: String, id: String, emoji: String): ChatDeskBridgeCache =
        updateLine(cache, chatJid, id) { it.copy(reaction = emoji) }

    fun applyLocalEdit(cache: ChatDeskBridgeCache, chatJid: String, id: String, newText: String): ChatDeskBridgeCache {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return cache
        val next = updateLine(cache, chatJid, id) { if (it.fromMe && !it.deleted) it.copy(text = trimmed, edited = true) else it }
        val updated = next.messages[chatJid].orEmpty().firstOrNull { it.id == id } ?: return cache
        if (lastLine(cache, chatJid)?.id == id) {
            return next.copy(threads = next.threads.map { if (it.jid == chatJid) it.copy(lastText = updated.text, lastTimestamp = updated.timestamp) else it })
        }
        return next
    }

    private fun lastLine(cache: ChatDeskBridgeCache, chatJid: String): ChatDeskLine? =
        cache.messages[chatJid].orEmpty().maxByOrNull { it.timestamp }

    fun applyLocalRevoke(cache: ChatDeskBridgeCache, chatJid: String, id: String): ChatDeskBridgeCache {
        val next = updateLine(cache, chatJid, id) { if (it.fromMe) it.copy(deleted = true, reaction = "") else it }
        if (lastLine(cache, chatJid)?.id == id) {
            return next.copy(threads = next.threads.map { if (it.jid == chatJid) it.copy(lastText = "此消息已撤回") else it })
        }
        return next
    }

    fun applyRemoteReaction(cache: ChatDeskBridgeCache, chatJid: String, targetId: String, emoji: String): ChatDeskBridgeCache =
        updateLine(cache, chatJid, targetId) { if (it.deleted) it else it.copy(reaction = emoji) }

    fun applyRemoteEdit(cache: ChatDeskBridgeCache, chatJid: String, targetId: String, newText: String): ChatDeskBridgeCache {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return cache
        val next = updateLine(cache, chatJid, targetId) { if (it.deleted) it else it.copy(text = trimmed, edited = true) }
        val updated = next.messages[chatJid].orEmpty().firstOrNull { it.id == targetId } ?: return cache
        if (lastLine(next, chatJid)?.id == targetId) {
            return next.copy(threads = next.threads.map { if (it.jid == chatJid) it.copy(lastText = updated.text, lastTimestamp = updated.timestamp) else it })
        }
        return next
    }

    fun applyRemoteRevoke(cache: ChatDeskBridgeCache, chatJid: String, targetId: String): ChatDeskBridgeCache {
        val next = updateLine(cache, chatJid, targetId) { it.copy(deleted = true, reaction = "") }
        if (lastLine(next, chatJid)?.id == targetId) {
            return next.copy(threads = next.threads.map { if (it.jid == chatJid) it.copy(lastText = "此消息已撤回") else it })
        }
        return next
    }

    fun applyMediaDownloaded(cache: ChatDeskBridgeCache, chatJid: String, messageId: String, localPath: String): ChatDeskBridgeCache {
        if (localPath.isBlank()) return cache
        return updateLine(cache, chatJid, messageId) { line ->
            line.copy(mediaPath = localPath, msgType = line.msgType.ifBlank { "IMAGE" }, text = line.text.ifBlank { "[图片]" })
        }
    }

    fun isFallbackName(name: String): Boolean {
        val n = name.trim()
        return n.isEmpty() || n.startsWith("联系人 …") || n.startsWith("群组 ") || n.startsWith("+") || n.contains("@") || n == "等待消息…"
    }

    fun applyContactNames(cache: ChatDeskBridgeCache, names: List<ChatDeskBridgeEvent.ContactName>): ChatDeskBridgeCache {
        if (names.isEmpty()) return cache
        val updated = cache.contactNames.toMutableMap()
        for (entry in names) {
            val jid = entry.jid.trim()
            val name = entry.name.trim()
            if (jid.isNotEmpty() && name.isNotEmpty() && !isFallbackName(name)) updated[jid] = name
        }
        if (updated == cache.contactNames) return cache
        val threads = cache.threads.map { thread ->
            val direct = updated[thread.jid]
            val sender = cache.messages[thread.jid].orEmpty().mapNotNull { updated[it.senderJid] }.firstOrNull { !isFallbackName(it) }
            val resolved = direct ?: sender
            if (!resolved.isNullOrBlank() && (thread.name.isBlank() || isFallbackName(thread.name) || thread.name == shortBridgeJid(thread.jid))) thread.copy(name = resolved) else thread
        }
        val messages = cache.messages.mapValues { (_, lines) ->
            lines.map { line ->
                val resolved = updated[line.senderJid]
                if (!resolved.isNullOrBlank() && resolved != line.senderName && (line.senderName.isBlank() || isFallbackName(line.senderName))) line.copy(senderName = resolved) else line
            }
        }
        return cache.copy(contactNames = updated, threads = threads, messages = messages)
    }

    fun applyHistory(
        cache: ChatDeskBridgeCache, chatJid: String, name: String, archived: Boolean, pinned: Int, unread: Int,
        lastTimestamp: Long, messages: List<ChatDeskIncomingMessage>
    ): ChatDeskBridgeCache {
        if (chatJid.isBlank()) return cache
        val existing = cache.messages[chatJid].orEmpty()
        val seen = existing.map { it.id }.toMutableSet()
        val newLines = messages.mapNotNull { m ->
            if (m.id.isBlank() || !seen.add(m.id)) return@mapNotNull null
            val preview = m.text.ifBlank { if (m.msgType == "TEXT") "" else bridgeMessageLabel(m.msgType) }
            ChatDeskLine(
                id = m.id, chatJid = chatJid, senderJid = m.senderJid, senderName = m.senderName.ifBlank { cache.contactNames[m.senderJid].orEmpty() }, fromMe = m.fromMe,
                timestamp = m.timestamp, text = preview, status = if (m.fromMe) "SENT" else "RECEIVED", msgType = m.msgType
            )
        }
        val all = (existing + newLines).sortedBy { it.timestamp }.takeLast(800)
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val latest = all.maxByOrNull { it.timestamp }
        val oldName = old?.name.orEmpty()
        val knownName = cache.contactNames[chatJid].orEmpty()
        val messageName = messages.firstOrNull { !it.fromMe && it.senderName.isNotBlank() }?.senderName.orEmpty()
        val mergedName = when {
            name.isNotBlank() && !isFallbackName(name) -> name.trim()
            knownName.isNotBlank() -> knownName
            oldName.isNotBlank() && !isFallbackName(oldName) -> oldName
            name.isNotBlank() -> name.trim()
            messageName.isNotBlank() -> messageName
            oldName.isNotBlank() -> oldName
            else -> shortBridgeJid(chatJid)
        }
        val thread = ChatDeskThread(
            jid = chatJid, name = mergedName,
            lastText = latest?.text.orEmpty().ifBlank { old?.lastText.orEmpty() },
            lastTimestamp = maxOf(old?.lastTimestamp ?: 0L, lastTimestamp, latest?.timestamp ?: 0L),
            archived = archived, pinned = pinned, unread = unread
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread)
            .sortedWith(compareByDescending<ChatDeskThread> { it.pinned > 0 }.thenByDescending { it.lastTimestamp })
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to all))
    }

    fun shortBridgeJid(jid: String): String = when {
        jid.endsWith("@s.whatsapp.net") -> "+" + jid.substringBefore("@")
        jid.endsWith("@g.us") -> "群组 " + jid.substringBefore("@").takeLast(6)
        jid.endsWith("@lid") -> "联系人 …" + jid.substringBefore("@").takeLast(6)
        jid == "status@broadcast" -> "状态"
        else -> jid
    }
}

private fun bridgeMessageLabel(type: String): String = when (type.uppercase()) {
    "IMAGE" -> "[图片]"
    "VIDEO" -> "[视频]"
    "AUDIO" -> "[语音/音频]"
    "DOCUMENT" -> "[文件]"
    "STICKER" -> "[贴纸]"
    "LOCATION" -> "[位置]"
    "CONTACT" -> "[联系人]"
    "UNSUPPORTED" -> "[暂不支持的消息]"
    else -> "[$type]"
}
