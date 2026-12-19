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
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val locked: Boolean = false,
    val unread: Int = 0,
    val unreadIds: List<String> = emptyList()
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
    val fileSize: Long = 0L,
    val durationSeconds: Int = 0,
    val locationName: String = "",
    val locationAddress: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val contactName: String = "",
    val contactPhone: String = "",
    val pollQuestion: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollSelectable: Int = 0,
    val pollVoteCounts: List<Int> = emptyList(),
    val pollMyVotes: List<String> = emptyList(),
    val starred: Boolean = false,
    val quotedId: String = "",
    val quotedText: String = "",
    val playedSent: Boolean = false
)

@Serializable
data class ChatDeskBridgeCache(
    val ownJid: String = "",
    val threads: List<ChatDeskThread> = emptyList(),
    val messages: Map<String, List<ChatDeskLine>> = emptyMap(),
    val contactNames: Map<String, String> = emptyMap(),
    val jidAliases: Map<String, String> = emptyMap(),
    val drafts: Map<String, String> = emptyMap(),
    val localNotes: Map<String, String> = emptyMap(),
    val mediaVisibility: Map<String, Boolean> = emptyMap()
)

/** Pure transformations for the ChatDesk-owned bridge UI cache. */
object ChatDeskBridgeCacheOps {
    fun ingest(cache: ChatDeskBridgeCache, message: ChatDeskIncomingMessage): ChatDeskBridgeCache {
        if (message.id.isBlank() || message.chatJid.isBlank()) return cache
        val owned = applyOwnJid(cache, message.ownJid)
        val working = if (message.chatAltJid.isNotBlank() && !message.chatJid.endsWith("@g.us") && !message.chatAltJid.endsWith("@g.us")) {
            applyIdentityMappings(owned, listOf(ChatDeskBridgeEvent.JidAlias(message.chatJid, message.chatAltJid)))
        } else owned
        val chatKey = canonical(working, message.chatJid)
        val senderKey = canonical(working, message.senderJid)
        val existing = working.messages[chatKey].orEmpty()
        if (existing.any { it.id == message.id }) return working
        val preview = message.text.ifBlank {
            when {
                message.msgType == "TEXT" -> ""
                message.msgType.equals("AUDIO", ignoreCase = true) && message.durationSeconds > 0 -> "[语音] ${bridgeAudioDuration(message.durationSeconds)}"
                message.msgType.equals("VIDEO", ignoreCase = true) && message.durationSeconds > 0 -> "[视频] ${bridgeAudioDuration(message.durationSeconds)}"
                message.msgType.equals("DOCUMENT", ignoreCase = true) && message.fileName.isNotBlank() -> "[文件] ${message.fileName}"
                message.msgType.equals("LOCATION", ignoreCase = true) -> if (message.locationName.isNotBlank()) "[位置] ${message.locationName}" else "[位置]"
                message.msgType.equals("CONTACT", ignoreCase = true) -> if (message.contactName.isNotBlank()) "[联系人] ${message.contactName}" else "[联系人]"
                message.msgType.equals("POLL", ignoreCase = true) -> if (message.pollQuestion.isNotBlank()) "[投票] ${message.pollQuestion}" else "[投票]"
                else -> bridgeMessageLabel(message.msgType)
            }
        }
        val learnedName = working.contactNames[senderKey].orEmpty().ifBlank { working.contactNames[message.senderJid].orEmpty() }
        val line = ChatDeskLine(
            id = message.id, chatJid = chatKey, senderJid = senderKey,
            senderName = message.senderName.ifBlank { learnedName }, fromMe = message.fromMe, timestamp = message.timestamp,
            text = preview, status = if (message.fromMe) "SENT" else "RECEIVED",
            msgType = message.msgType, durationSeconds = message.durationSeconds,
            fileName = message.fileName, mimeType = message.mimeType, fileSize = message.fileSize,
            locationName = message.locationName, locationAddress = message.locationAddress,
            latitude = message.latitude, longitude = message.longitude,
            contactName = message.contactName, contactPhone = message.contactPhone,
            pollQuestion = message.pollQuestion, pollOptions = message.pollOptions, pollSelectable = message.pollSelectable,
            quotedId = message.quotedId, quotedText = message.quotedText
        )
        val lines = (existing + line).sortedBy { it.timestamp }
        val old = working.threads.firstOrNull { it.jid == chatKey }
        val oldName = old?.name.orEmpty()
        val incomingName = message.senderName.trim()
        val knownName = working.contactNames[chatKey].orEmpty().ifBlank { learnedName }
        val name = when {
            oldName.isNotBlank() && !isFallbackName(oldName) -> oldName
            incomingName.isNotBlank() -> incomingName
            knownName.isNotBlank() -> knownName
            oldName.isNotBlank() -> oldName
            else -> shortBridgeJid(senderKey.ifBlank { chatKey })
        }
        val thread = ChatDeskThread(
            jid = chatKey, name = name,
            lastText = preview,
            lastTimestamp = message.timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0,
            unread = (old?.unread ?: 0) + if (message.fromMe) 0 else 1,
            unreadIds = if (message.fromMe) old?.unreadIds.orEmpty() else (old?.unreadIds.orEmpty() + message.id).distinct()
        )
        val threads = (working.threads.filterNot { it.jid == chatKey } + thread).sortedByDescending { it.lastTimestamp }
        return working.copy(
            ownJid = working.ownJid,
            threads = threads, messages = working.messages + (chatKey to lines.takeLast(800))
        )
    }

    fun appendPending(cache: ChatDeskBridgeCache, chatJid: String, text: String, localId: String, timestamp: Long): ChatDeskBridgeCache {
        val line = ChatDeskLine(id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = text, status = "SENDING", msgType = "TEXT")
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = text, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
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
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingQuoted(cache: ChatDeskBridgeCache, chatJid: String, text: String, localId: String, timestamp: Long, quotedId: String, quotedText: String): ChatDeskBridgeCache {
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp,
            text = text, status = "SENDING", msgType = "TEXT", quotedId = quotedId, quotedText = quotedText
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = text, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(),
            muted = old?.muted ?: false, blocked = old?.blocked ?: false, locked = old?.locked ?: false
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
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingAudio(cache: ChatDeskBridgeCache, chatJid: String, localId: String, filePath: String, durationSeconds: Int, timestamp: Long): ChatDeskBridgeCache {
        val label = "[语音] ${bridgeAudioDuration(durationSeconds)}"
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = label,
            status = "SENDING", msgType = "AUDIO", mediaPath = filePath, mimeType = "audio/mp4", durationSeconds = durationSeconds
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = label, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingVideo(
        cache: ChatDeskBridgeCache, chatJid: String, localId: String, filePath: String, durationSeconds: Int,
        mimeType: String, caption: String, timestamp: Long
    ): ChatDeskBridgeCache {
        val label = caption.trim().ifBlank { if (durationSeconds > 0) "[视频] ${bridgeAudioDuration(durationSeconds)}" else "[视频]" }
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = label,
            status = "SENDING", msgType = "VIDEO", mediaPath = filePath, mimeType = mimeType.ifBlank { "video/mp4" }, durationSeconds = durationSeconds
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = label, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingLocation(
        cache: ChatDeskBridgeCache, chatJid: String, localId: String, latitude: Double, longitude: Double,
        name: String, timestamp: Long
    ): ChatDeskBridgeCache {
        val label = name.trim().ifBlank { "我的位置" }
        val preview = "[位置] $label"
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = preview,
            status = "SENDING", msgType = "LOCATION", locationName = label, latitude = latitude, longitude = longitude
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = preview, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingContact(
        cache: ChatDeskBridgeCache, chatJid: String, localId: String, name: String, phone: String, timestamp: Long
    ): ChatDeskBridgeCache {
        val label = name.trim()
        if (label.isEmpty()) return cache
        val phoneClean = phone.trim()
        val preview = "[联系人] $label"
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = preview,
            status = "SENDING", msgType = "CONTACT", contactName = label, contactPhone = phoneClean
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = preview, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun appendPendingPoll(
        cache: ChatDeskBridgeCache, chatJid: String, localId: String, question: String, options: List<String>,
        selectableCount: Int, timestamp: Long
    ): ChatDeskBridgeCache {
        val cleanQuestion = question.trim()
        val cleanOptions = options.map { it.trim() }.filter { it.isNotEmpty() }
        if (cleanQuestion.isEmpty() || cleanOptions.size < 2) return cache
        val selectable = selectableCount.coerceIn(1, cleanOptions.size)
        val preview = "[投票] $cleanQuestion"
        val line = ChatDeskLine(
            id = localId, chatJid = chatJid, senderName = "我", fromMe = true, timestamp = timestamp, text = preview,
            status = "SENDING", msgType = "POLL", pollQuestion = cleanQuestion, pollOptions = cleanOptions, pollSelectable = selectable
        )
        val lines = (cache.messages[chatJid].orEmpty() + line).sortedBy { it.timestamp }
        val old = cache.threads.firstOrNull { it.jid == chatJid }
        val thread = ChatDeskThread(
            jid = chatJid, name = old?.name.orEmpty().ifBlank { shortBridgeJid(chatJid) }, lastText = preview, lastTimestamp = timestamp,
            archived = old?.archived ?: false, pinned = old?.pinned ?: 0, unread = old?.unread ?: 0, unreadIds = old?.unreadIds.orEmpty(), muted = old?.muted ?: false, blocked = old?.blocked ?: false
        )
        val threads = (cache.threads.filterNot { it.jid == chatJid } + thread).sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = cache.messages + (chatJid to lines.takeLast(800)))
    }

    fun mark(cache: ChatDeskBridgeCache, chatJid: String, localId: String, status: String, serverId: String = "", failure: String = ""): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val lines = cache.messages[key].orEmpty()
        if (lines.none { it.id == localId }) return cache
        val updated = lines.map { line ->
            if (line.id == localId) line.copy(id = serverId.ifBlank { line.id }, status = status, failure = failure) else line
        }
        return cache.copy(messages = cache.messages + (key to updated))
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
        val key = canonical(cache, chatJid)
        val chats = if (chatJid.isNotBlank() && cache.messages.containsKey(key)) listOf(key) else cache.messages.keys.toList()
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
        val key = canonical(cache, chatJid)
        val lines = cache.messages[key] ?: return cache
        if (lines.none { it.id == id }) return cache
        return cache.copy(messages = cache.messages + (key to lines.map { if (it.id == id) transform(it) else it }))
    }

    fun applyLocalReaction(cache: ChatDeskBridgeCache, chatJid: String, id: String, emoji: String): ChatDeskBridgeCache =
        updateLine(cache, chatJid, id) { it.copy(reaction = emoji) }

    fun applyLocalEdit(cache: ChatDeskBridgeCache, chatJid: String, id: String, newText: String): ChatDeskBridgeCache {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return cache
        val next = updateLine(cache, chatJid, id) { if (it.fromMe && !it.deleted) it.copy(text = trimmed, edited = true) else it }
        val key = canonical(next, chatJid)
        val updated = next.messages[key].orEmpty().firstOrNull { it.id == id } ?: return cache
        if (lastLine(cache, key)?.id == id) {
            return next.copy(threads = next.threads.map { if (it.jid == key) it.copy(lastText = updated.text, lastTimestamp = updated.timestamp) else it })
        }
        return next
    }

    private fun lastLine(cache: ChatDeskBridgeCache, chatJid: String): ChatDeskLine? =
        cache.messages[chatJid].orEmpty().maxByOrNull { it.timestamp }

    fun applyLocalRevoke(cache: ChatDeskBridgeCache, chatJid: String, id: String): ChatDeskBridgeCache {
        val next = updateLine(cache, chatJid, id) { if (it.fromMe) it.copy(deleted = true, reaction = "") else it }
        val key = canonical(next, chatJid)
        if (lastLine(cache, key)?.id == id) {
            return next.copy(threads = next.threads.map { if (it.jid == key) it.copy(lastText = "此消息已撤回") else it })
        }
        return next
    }

    fun applyRemoteReaction(cache: ChatDeskBridgeCache, chatJid: String, targetId: String, emoji: String): ChatDeskBridgeCache =
        updateLine(cache, chatJid, targetId) { if (it.deleted) it else it.copy(reaction = emoji) }

    fun applyRemoteEdit(cache: ChatDeskBridgeCache, chatJid: String, targetId: String, newText: String): ChatDeskBridgeCache {
        val trimmed = newText.trim()
        if (trimmed.isEmpty()) return cache
        val next = updateLine(cache, chatJid, targetId) { if (it.deleted) it else it.copy(text = trimmed, edited = true) }
        val key = canonical(next, chatJid)
        val updated = next.messages[key].orEmpty().firstOrNull { it.id == targetId } ?: return cache
        if (lastLine(next, key)?.id == targetId) {
            return next.copy(threads = next.threads.map { if (it.jid == key) it.copy(lastText = updated.text, lastTimestamp = updated.timestamp) else it })
        }
        return next
    }

    fun applyRemoteRevoke(cache: ChatDeskBridgeCache, chatJid: String, targetId: String): ChatDeskBridgeCache {
        val next = updateLine(cache, chatJid, targetId) { it.copy(deleted = true, reaction = "") }
        val key = canonical(next, chatJid)
        if (lastLine(next, key)?.id == targetId) {
            return next.copy(threads = next.threads.map { if (it.jid == key) it.copy(lastText = "此消息已撤回") else it })
        }
        return next
    }

    fun applyMediaDownloaded(cache: ChatDeskBridgeCache, chatJid: String, messageId: String, localPath: String): ChatDeskBridgeCache {
        if (localPath.isBlank()) return cache
        return updateLine(cache, chatJid, messageId) { line ->
            val type = line.msgType.ifBlank { "IMAGE" }
            val fallback = when (type.uppercase()) {
                "STICKER" -> "[贴纸]"
                "DOCUMENT" -> "[文件]"
                "AUDIO" -> "[语音/音频]"
                "VIDEO" -> "[视频]"
                else -> "[图片]"
            }
            line.copy(mediaPath = localPath, msgType = type, text = line.text.ifBlank { fallback })
        }
    }

    fun markThreadRead(cache: ChatDeskBridgeCache, chatJid: String): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val thread = cache.threads.firstOrNull { it.jid == key } ?: return cache
        if (thread.unread == 0) return cache
        return cache.copy(threads = cache.threads.map { if (it.jid == key) it.copy(unread = 0, unreadIds = emptyList()) else it })
    }

    /** Resolves each pending incoming id to its sender JID for group read receipts (participant required). */
    fun readReceiptEntries(cache: ChatDeskBridgeCache, chatJid: String, ids: List<String>): List<Pair<String, String>> {
        val key = canonical(cache, chatJid)
        val lines = cache.messages[key].orEmpty()
        return ids.distinct().filter { it.isNotBlank() && !it.startsWith("local-") }.mapNotNull { id ->
            val line = lines.firstOrNull { it.id == id } ?: return@mapNotNull null
            if (line.fromMe || line.deleted || line.senderJid.isBlank()) null else id to line.senderJid
        }
    }

    /** Returns (messageId, senderJidForGroupOrEmptyForDm) when a received audio message is eligible for a played receipt. */
    fun playedReceiptTarget(cache: ChatDeskBridgeCache, chatJid: String, id: String): Pair<String, String>? {
        if (id.isBlank() || id.startsWith("local-")) return null
        val key = canonical(cache, chatJid)
        val line = cache.messages[key]?.firstOrNull { it.id == id } ?: return null
        if (line.fromMe || line.deleted || line.playedSent || line.msgType.uppercase() != "AUDIO") return null
        val sender = if (key.endsWith("@g.us")) line.senderJid else ""
        if (key.endsWith("@g.us") && sender.isBlank()) return null
        return id to sender
    }

    fun markPlayedSent(cache: ChatDeskBridgeCache, chatJid: String, id: String): ChatDeskBridgeCache {
        if (id.isBlank()) return cache
        val key = canonical(cache, chatJid)
        val line = cache.messages[key]?.firstOrNull { it.id == id } ?: return cache
        if (line.fromMe || line.deleted || line.playedSent || line.msgType.uppercase() != "AUDIO") return cache
        return updateLine(cache, key, id) { it.copy(playedSent = true) }
    }

    /** Moves a failed outgoing line back to SENDING so a manual retry can reuse it in place. */
    fun markRetrying(cache: ChatDeskBridgeCache, chatJid: String, id: String): ChatDeskBridgeCache {
        if (id.isBlank()) return cache
        val key = canonical(cache, chatJid)
        val line = cache.messages[key]?.firstOrNull { it.id == id } ?: return cache
        if (!line.fromMe || line.deleted || line.status.uppercase() != "FAILED") return cache
        return updateLine(cache, key, id) { it.copy(status = "SENDING", failure = "") }
    }

    fun setDraft(cache: ChatDeskBridgeCache, chatJid: String, text: String): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        if (key.isBlank()) return cache
        val existing = cache.drafts[key].orEmpty()
        val value = text.take(4000)
        if (value == existing) return cache
        if (value.isBlank() && existing.isEmpty()) return cache
        val next = cache.drafts.toMutableMap()
        if (value.isBlank()) next.remove(key) else next[key] = value
        return cache.copy(drafts = next)
    }

    fun isFallbackName(name: String): Boolean {
        val n = name.trim()
        return n.isEmpty() || n.startsWith("联系人 …") || n.startsWith("群组 ") || n.startsWith("+") || n.contains("@") || n == "等待消息…"
    }

    fun canonical(cache: ChatDeskBridgeCache, jid: String): String {
        var cur = jid.trim()
        var hops = 0
        while (hops < 8) {
            val next = cache.jidAliases[cur]
            if (next.isNullOrBlank() || next == cur) break
            cur = next
            hops++
        }
        return cur
    }

    private fun mergeThreads(first: ChatDeskThread, second: ChatDeskThread): ChatDeskThread {
        val newest = if (second.lastTimestamp > first.lastTimestamp) second else first
        val name = when {
            !isFallbackName(first.name) -> first.name
            !isFallbackName(second.name) -> second.name
            first.name.isNotBlank() -> first.name
            else -> second.name
        }
        val unread = first.unread.toLong() + second.unread.toLong()
        return first.copy(
            name = name, lastText = newest.lastText, lastTimestamp = newest.lastTimestamp,
            archived = first.archived || second.archived, pinned = maxOf(first.pinned, second.pinned),
            muted = first.muted || second.muted,
            blocked = first.blocked || second.blocked,
            unread = unread.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            unreadIds = (first.unreadIds + second.unreadIds).distinct()
        )
    }

    fun applyIdentityMappings(cache: ChatDeskBridgeCache, mappings: List<ChatDeskBridgeEvent.JidAlias>): ChatDeskBridgeCache {
        if (mappings.isEmpty()) return cache
        val aliases = cache.jidAliases.toMutableMap()
        var changedAlias = false
        for (entry in mappings) {
            val a = entry.jid.trim()
            val b = entry.altJid.trim()
            if (a.isEmpty() || b.isEmpty() || a == b) continue
            if (a.endsWith("@g.us") || b.endsWith("@g.us") || a == "status@broadcast" || b == "status@broadcast") continue
            val existingA = cache.jidAliases[a]
            val existingB = cache.jidAliases[b]
            val canonical = when {
                cache.jidAliases.containsKey(a) -> canonical(cache, a)
                cache.jidAliases.containsKey(b) -> canonical(cache, b)
                a.endsWith("@s.whatsapp.net") -> a
                b.endsWith("@s.whatsapp.net") -> b
                else -> a
            }
            for (key in listOf(a, b)) {
                if (key == canonical) {
                    if (aliases.remove(key) != null) changedAlias = true
                } else if (aliases[key] != canonical) {
                    aliases[key] = canonical
                    changedAlias = true
                }
            }
            for ((k, v) in aliases.toList()) {
                if (k != canonical && (v == a || v == b) && v != canonical) { aliases[k] = canonical; changedAlias = true }
            }
        }
        if (!changedAlias) return cache
        fun resolve(jid: String): String {
            var cur = jid
            var hops = 0
            while (hops < 8) {
                val next = aliases[cur]
                if (next.isNullOrBlank() || next == cur) break
                cur = next; hops++
            }
            return cur
        }
        val names = cache.contactNames.toMutableMap()
        for (alias in aliases.keys.toList()) {
            val root = resolve(alias)
            val known = names[alias] ?: names[root]
            if (!known.isNullOrBlank()) {
                if (names[alias].isNullOrBlank()) names[alias] = known
                if (names[root].isNullOrBlank()) names[root] = known
            }
        }
        val byThread = LinkedHashMap<String, ChatDeskThread>()
        for (thread in cache.threads) {
            val key = resolve(thread.jid)
            val normalized = thread.copy(jid = key)
            val previous = byThread[key]
            byThread[key] = if (previous == null) normalized else mergeThreads(previous, normalized)
        }
        for ((key, thread) in byThread.toList()) {
            if (isFallbackName(thread.name)) {
                val known = names[key]
                if (!known.isNullOrBlank() && !isFallbackName(known)) byThread[key] = thread.copy(name = known)
            }
        }
        val mergedMessages = LinkedHashMap<String, List<ChatDeskLine>>()
        for ((jid, lines) in cache.messages) {
            val key = resolve(jid)
            val combined = (mergedMessages[key].orEmpty() + lines.map { it.copy(chatJid = key) }).associateBy { it.id }.values.sortedBy { it.timestamp }
            mergedMessages[key] = combined.takeLast(800)
        }
        val threads = byThread.values.map { thread ->
            val latest = mergedMessages[thread.jid]?.maxByOrNull { it.timestamp }
            if (latest != null && latest.timestamp > thread.lastTimestamp) thread.copy(lastTimestamp = latest.timestamp, lastText = latest.text) else thread
        }.sortedByDescending { it.lastTimestamp }
        return cache.copy(threads = threads, messages = mergedMessages, contactNames = names, jidAliases = aliases)
    }

    /**
     * Assigns the owning account to the cache. A genuinely different non-blank account starts a fresh cache so
     * the previous account's drafts, contact names, aliases, threads and pending sends are never shown or reused.
     */
    fun applyOwnJid(cache: ChatDeskBridgeCache, ownJid: String): ChatDeskBridgeCache {
        val clean = ownJid.trim()
        if (clean.isEmpty()) return cache
        return when {
            cache.ownJid.isBlank() -> cache.copy(ownJid = clean)
            cache.ownJid == clean -> cache
            else -> ChatDeskBridgeCache(ownJid = clean)
        }
    }

    /**
     * On app start, an own local message still marked SENDING cannot still be in-flight: the process that owned
     * the request is gone. Mark it FAILED with an honest "may duplicate" warning so the user can retry it.
     */
    fun recoverInterruptedSends(cache: ChatDeskBridgeCache): ChatDeskBridgeCache {
        var changed = false
        val recovered = cache.messages.mapValues { (_, lines) ->
            lines.map { line ->
                if (line.fromMe && !line.deleted && line.id.startsWith("local-") && line.status.equals("SENDING", ignoreCase = true)) {
                    changed = true
                    line.copy(status = "FAILED", failure = "发送已中断，未确认是否到达；重发可能重复")
                } else line
            }
        }
        return if (changed) cache.copy(messages = recovered) else cache
    }

    /** Applies a confirmed WhatsApp chat action to the local thread projection. Never call before backend ok=true. */
    fun applyChatAction(cache: ChatDeskBridgeCache, chatJid: String, action: String): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val thread = cache.threads.firstOrNull { it.jid == key } ?: return cache
        val updated = when (action.trim().lowercase()) {
            "archive" -> thread.copy(archived = true)
            "unarchive" -> thread.copy(archived = false)
            "pin" -> thread.copy(pinned = 1)
            "unpin" -> thread.copy(pinned = 0)
            "mute" -> thread.copy(muted = true)
            "unmute" -> thread.copy(muted = false)
            "lock" -> thread.copy(locked = true)
            "unlock" -> thread.copy(locked = false)
            else -> return cache
        }
        if (updated == thread) return cache
        val threads = (cache.threads.filterNot { it.jid == key } + updated)
            .sortedWith(compareByDescending<ChatDeskThread> { it.pinned > 0 }.thenByDescending { it.lastTimestamp })
        return cache.copy(threads = threads)
    }

    /** Applies a WhatsApp-confirmed blocking state or a fresh is_blocked query result to the thread projection. */
    fun applyBlockState(cache: ChatDeskBridgeCache, chatJid: String, blocked: Boolean): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val thread = cache.threads.firstOrNull { it.jid == key } ?: return cache
        if (thread.blocked == blocked) return cache
        return cache.copy(threads = cache.threads.map { if (it.jid == key) it.copy(blocked = blocked) else it })
    }

    /** Applies decrypted poll tallies to the existing POLL message line in the given chat. */
    fun applyPollUpdated(cache: ChatDeskBridgeCache, chatJid: String, messageId: String, counts: List<Int>, myVotes: List<String>): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val lines = cache.messages[key] ?: return cache
        var changed = false
        val next = lines.map { line ->
            if (line.id == messageId && line.msgType.equals("POLL", ignoreCase = true)) {
                val updated = line.copy(pollVoteCounts = counts, pollMyVotes = myVotes.ifEmpty { line.pollMyVotes })
                if (updated != line) changed = true
                updated
            } else line
        }
        if (!changed) return cache
        return cache.copy(messages = cache.messages + (key to next))
    }

    /** Local-only contact note. It never leaves this device and never claims to be a WhatsApp note. */
    fun setLocalNote(cache: ChatDeskBridgeCache, chatJid: String, text: String): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val clean = text.trim().take(500)
        val next = if (clean.isEmpty()) cache.localNotes - key else cache.localNotes + (key to clean)
        return if (next == cache.localNotes) cache else cache.copy(localNotes = next)
    }

    /** Local-only per-chat preference: true hides media previews in the chat. */
    fun setMediaHidden(cache: ChatDeskBridgeCache, chatJid: String, hidden: Boolean): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val next = if (hidden) cache.mediaVisibility + (key to true) else cache.mediaVisibility - key
        return if (next == cache.mediaVisibility) cache else cache.copy(mediaVisibility = next)
    }

    /** Applies a WhatsApp-confirmed star state (or remote StarUpdate) to one message line. */
    fun applyStarred(cache: ChatDeskBridgeCache, chatJid: String, messageId: String, starred: Boolean): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val lines = cache.messages[key] ?: return cache
        var changed = false
        val next = lines.map { line ->
            if (line.id == messageId && line.starred != starred) { changed = true; line.copy(starred = starred) } else line
        }
        if (!changed) return cache
        return cache.copy(messages = cache.messages + (key to next))
    }

    /** After WhatsApp confirms clear/delete chat: clear local projection, optionally removing the thread. */
    fun applyChatCleared(cache: ChatDeskBridgeCache, chatJid: String, deleteThread: Boolean): ChatDeskBridgeCache {
        val key = canonical(cache, chatJid)
        val messages = if (cache.messages.containsKey(key)) cache.messages - key else cache.messages
        val threads = if (deleteThread) cache.threads.filterNot { it.jid == key }
            else cache.threads.map { if (it.jid == key) it.copy(lastText = "", lastTimestamp = 0L, unread = 0, unreadIds = emptyList()) else it }
        return cache.copy(threads = threads, messages = messages)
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
        val key = canonical(cache, chatJid)
        val existing = cache.messages[key].orEmpty()
        val seen = existing.map { it.id }.toMutableSet()
        val newLines = messages.mapNotNull { m ->
            if (m.id.isBlank() || !seen.add(m.id)) return@mapNotNull null
            val preview = m.text.ifBlank {
                when {
                    m.msgType == "TEXT" -> ""
                    m.msgType.equals("AUDIO", ignoreCase = true) && m.durationSeconds > 0 -> "[语音] ${bridgeAudioDuration(m.durationSeconds)}"
                    m.msgType.equals("VIDEO", ignoreCase = true) && m.durationSeconds > 0 -> "[视频] ${bridgeAudioDuration(m.durationSeconds)}"
                    m.msgType.equals("DOCUMENT", ignoreCase = true) && m.fileName.isNotBlank() -> "[文件] ${m.fileName}"
                    m.msgType.equals("LOCATION", ignoreCase = true) -> if (m.locationName.isNotBlank()) "[位置] ${m.locationName}" else "[位置]"
                    m.msgType.equals("CONTACT", ignoreCase = true) -> if (m.contactName.isNotBlank()) "[联系人] ${m.contactName}" else "[联系人]"
                    m.msgType.equals("POLL", ignoreCase = true) -> if (m.pollQuestion.isNotBlank()) "[投票] ${m.pollQuestion}" else "[投票]"
                    else -> bridgeMessageLabel(m.msgType)
                }
            }
            ChatDeskLine(
                id = m.id, chatJid = key, senderJid = canonical(cache, m.senderJid), senderName = m.senderName.ifBlank { cache.contactNames[m.senderJid].orEmpty() }, fromMe = m.fromMe,
                timestamp = m.timestamp, text = preview, status = if (m.fromMe) "SENT" else "RECEIVED", msgType = m.msgType, durationSeconds = m.durationSeconds,
                fileName = m.fileName, mimeType = m.mimeType, fileSize = m.fileSize,
                locationName = m.locationName, locationAddress = m.locationAddress,
                latitude = m.latitude, longitude = m.longitude,
                contactName = m.contactName, contactPhone = m.contactPhone,
                pollQuestion = m.pollQuestion, pollOptions = m.pollOptions, pollSelectable = m.pollSelectable
            )
        }
        val all = (existing + newLines).sortedBy { it.timestamp }.takeLast(800)
        val old = cache.threads.firstOrNull { it.jid == key }
        val latest = all.maxByOrNull { it.timestamp }
        val oldName = old?.name.orEmpty()
        val knownName = cache.contactNames[key].orEmpty()
        val messageName = messages.firstOrNull { !it.fromMe && it.senderName.isNotBlank() }?.senderName.orEmpty()
        val mergedName = when {
            name.isNotBlank() && !isFallbackName(name) -> name.trim()
            knownName.isNotBlank() -> knownName
            oldName.isNotBlank() && !isFallbackName(oldName) -> oldName
            name.isNotBlank() -> name.trim()
            messageName.isNotBlank() -> messageName
            oldName.isNotBlank() -> oldName
            else -> shortBridgeJid(key)
        }
        val thread = ChatDeskThread(
            jid = key, name = mergedName,
            lastText = latest?.text.orEmpty().ifBlank { old?.lastText.orEmpty() },
            lastTimestamp = maxOf(old?.lastTimestamp ?: 0L, lastTimestamp, latest?.timestamp ?: 0L),
            archived = archived, pinned = pinned, muted = old?.muted ?: false, blocked = old?.blocked ?: false, unread = unread
            , unreadIds = if (unread > 0) old?.unreadIds.orEmpty() else emptyList()
        )
        val threads = (cache.threads.filterNot { it.jid == key } + thread)
            .sortedWith(compareByDescending<ChatDeskThread> { it.pinned > 0 }.thenByDescending { it.lastTimestamp })
        return cache.copy(threads = threads, messages = cache.messages + (key to all))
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

fun bridgeAudioDuration(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60)
}
