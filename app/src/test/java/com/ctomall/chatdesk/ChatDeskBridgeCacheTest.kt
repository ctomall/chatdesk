package com.ctomall.chatdesk

import com.ctomall.chatdesk.bridge.ChatDeskIncomingMessage
import com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskBridgeCacheTest {
    private fun incoming(id: String, chat: String, text: String, ts: Long, fromMe: Boolean = false, sender: String = "Alice") =
        ChatDeskIncomingMessage(id, chat, "123@s.whatsapp.net", sender, fromMe, ts, text, "TEXT", "999@s.whatsapp.net")

    @Test fun incomingMessagesCreateThreadsAndDeduplicateById() {
        var cache = ChatDeskBridgeCache()
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m1", "123@s.whatsapp.net", "你好", 1000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m1", "123@s.whatsapp.net", "重复", 1001L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m2", "123@s.whatsapp.net", "第二条", 2000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m3", "456@s.whatsapp.net", "别的会话", 1500L, sender = "Bob"))
        assertEquals("999@s.whatsapp.net", cache.ownJid)
        assertEquals(2, cache.threads.size)
        assertEquals("123@s.whatsapp.net", cache.threads.first().jid)
        assertEquals(2, cache.messages["123@s.whatsapp.net"]!!.size)
        assertEquals("第二条", cache.threads.first().lastText)
        assertEquals("Bob", cache.messages["456@s.whatsapp.net"]!!.single().senderName)
    }

    @Test fun outboundPendingThenSentOrFailedUpdatesCache() {
        var cache = ChatDeskBridgeCacheOps.appendPending(ChatDeskBridgeCache(), "123@s.whatsapp.net", "发出去了", "local-1", 5000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertTrue(pending.fromMe)
        assertEquals("SENDING", pending.status)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-1", "SENT", serverId = "srv-1")
        val sent = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("srv-1", sent.id)
        assertEquals("SENT", sent.status)
        assertFalse(sent.text.isBlank())
        cache = ChatDeskBridgeCacheOps.appendPending(cache, "123@s.whatsapp.net", "会失败", "local-2", 6000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-2", "FAILED", failure = "offline")
        val failed = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "local-2" }
        assertEquals("FAILED", failed.status)
        assertEquals("offline", failed.failure)
        assertEquals("+123", ChatDeskBridgeCacheOps.shortBridgeJid("123@s.whatsapp.net"))
    }

    @Test fun receiptsUpgradeOwnMessagesAndNeverDowngrade() {
        var cache = ChatDeskBridgeCacheOps.appendPending(ChatDeskBridgeCache(), "123@s.whatsapp.net", "hello", "local-1", 1000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-1", "SENT", serverId = "srv-1")
        cache = ChatDeskBridgeCacheOps.applyReceipt(cache, "123@s.whatsapp.net", listOf("srv-1"), "DELIVERED")
        assertEquals("DELIVERED", cache.messages["123@s.whatsapp.net"]!!.single().status)
        cache = ChatDeskBridgeCacheOps.applyReceipt(cache, "123@s.whatsapp.net", listOf("srv-1"), "READ")
        assertEquals("READ", cache.messages["123@s.whatsapp.net"]!!.single().status)
        cache = ChatDeskBridgeCacheOps.applyReceipt(cache, "123@s.whatsapp.net", listOf("srv-1"), "DELIVERED")
        assertEquals("READ", cache.messages["123@s.whatsapp.net"]!!.single().status)
        cache = ChatDeskBridgeCacheOps.applyReceipt(cache, "123@s.whatsapp.net", listOf("unknown"), "READ")
        assertEquals("READ", cache.messages["123@s.whatsapp.net"]!!.single().status)
        val incoming = ChatDeskBridgeCacheOps.ingest(cache, incoming("peer-1", "123@s.whatsapp.net", "来自对方", 2000L))
        val afterReceipt = ChatDeskBridgeCacheOps.applyReceipt(incoming, "123@s.whatsapp.net", listOf("peer-1"), "READ")
        assertEquals("RECEIVED", afterReceipt.messages["123@s.whatsapp.net"]!!.first { it.id == "peer-1" }.status)
    }

    @Test fun localReactionEditAndRevokeUpdateOwnMessagesOnly() {
        var cache = ChatDeskBridgeCacheOps.appendPending(ChatDeskBridgeCache(), "123@s.whatsapp.net", "原文", "local-1", 1000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-1", "SENT", serverId = "srv-1")
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("peer-1", "123@s.whatsapp.net", "对方原文", 900L))
        cache = ChatDeskBridgeCacheOps.applyLocalReaction(cache, "123@s.whatsapp.net", "srv-1", "❤️")
        assertEquals("❤️", cache.messages["123@s.whatsapp.net"]!!.first { it.id == "srv-1" }.reaction)
        cache = ChatDeskBridgeCacheOps.applyLocalReaction(cache, "123@s.whatsapp.net", "srv-1", "")
        assertEquals("", cache.messages["123@s.whatsapp.net"]!!.first { it.id == "srv-1" }.reaction)
        cache = ChatDeskBridgeCacheOps.applyLocalEdit(cache, "123@s.whatsapp.net", "srv-1", "编辑后的正文")
        val edited = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "srv-1" }
        assertEquals("编辑后的正文", edited.text)
        assertTrue(edited.edited)
        assertEquals("编辑后的正文", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.applyLocalEdit(cache, "123@s.whatsapp.net", "peer-1", "不应修改对方")
        assertEquals("对方原文", cache.messages["123@s.whatsapp.net"]!!.first { it.id == "peer-1" }.text)
        cache = ChatDeskBridgeCacheOps.applyLocalRevoke(cache, "123@s.whatsapp.net", "peer-1")
        assertFalse(cache.messages["123@s.whatsapp.net"]!!.first { it.id == "peer-1" }.deleted)
        cache = ChatDeskBridgeCacheOps.applyLocalRevoke(cache, "123@s.whatsapp.net", "srv-1")
        val revoked = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "srv-1" }
        assertTrue(revoked.deleted)
        assertTrue(revoked.text.isNotBlank())
        assertEquals("此消息已撤回", cache.threads.single().lastText)
    }

    @Test fun remoteReactionEditAndRevokeUpdateIncomingMessages() {
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("peer-1", "123@s.whatsapp.net", "原文", 1000L))
        cache = ChatDeskBridgeCacheOps.applyRemoteReaction(cache, "123@s.whatsapp.net", "peer-1", "😂")
        assertEquals("😂", cache.messages["123@s.whatsapp.net"]!!.single().reaction)
        cache = ChatDeskBridgeCacheOps.applyRemoteEdit(cache, "123@s.whatsapp.net", "peer-1", "对方编辑后")
        val edited = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("对方编辑后", edited.text)
        assertTrue(edited.edited)
        assertEquals("对方编辑后", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.applyRemoteRevoke(cache, "123@s.whatsapp.net", "peer-1")
        val revoked = cache.messages["123@s.whatsapp.net"]!!.single()
        assertTrue(revoked.deleted)
        assertEquals("", revoked.reaction)
        assertTrue(revoked.text.isNotBlank())
        assertEquals("此消息已撤回", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.applyRemoteReaction(cache, "123@s.whatsapp.net", "peer-1", "❤️")
        assertEquals("", cache.messages["123@s.whatsapp.net"]!!.single().reaction)
        cache = ChatDeskBridgeCacheOps.applyRemoteEdit(cache, "123@s.whatsapp.net", "peer-1", "不应复活")
        assertEquals("对方编辑后", cache.messages["123@s.whatsapp.net"]!!.single().text)
    }

    @Test fun nonTextMessagesGetReadablePreviewInsteadOfUnsupported() {
        var cache = ChatDeskBridgeCache()
        val image = ChatDeskIncomingMessage("img-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 1000L, "", "IMAGE", "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, image)
        assertEquals("[图片]", cache.threads.single().lastText)
        assertEquals("[图片]", cache.messages["123@s.whatsapp.net"]!!.single().text)
        val document = ChatDeskIncomingMessage("doc-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 2000L, "", "DOCUMENT", "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, document)
        assertEquals("[文件]", cache.threads.single().lastText)
        assertEquals(2, cache.messages["123@s.whatsapp.net"]!!.size)
    }

    @Test fun historyMergesThreadsMessagesMetadataAndDeduplicates() {
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("live-1", "123@s.whatsapp.net", "实时消息", 3000L))
        val historyMessages = listOf(
            incoming("hist-1", "123@s.whatsapp.net", "更早的消息", 1000L),
            incoming("hist-2", "123@s.whatsapp.net", "第二条历史", 2000L),
            incoming("live-1", "123@s.whatsapp.net", "重复实时", 3000L)
        )
        cache = ChatDeskBridgeCacheOps.applyHistory(cache, "123@s.whatsapp.net", "Alice 备注", archived = true, pinned = 1, unread = 2, lastTimestamp = 3000L, messages = historyMessages)
        val thread = cache.threads.first { it.jid == "123@s.whatsapp.net" }
        assertEquals("Alice 备注", thread.name)
        assertTrue(thread.archived)
        assertEquals(1, thread.pinned)
        assertEquals(2, thread.unread)
        assertEquals("实时消息", thread.lastText)
        assertEquals(listOf("hist-1", "hist-2", "live-1"), cache.messages["123@s.whatsapp.net"]!!.map { it.id })
        cache = ChatDeskBridgeCacheOps.applyHistory(cache, "456@s.whatsapp.net", "Bob", archived = false, pinned = 0, unread = 1, lastTimestamp = 5000L, messages = emptyList())
        assertEquals(2, cache.threads.size)
        assertEquals("Bob", cache.threads.first { it.jid == "456@s.whatsapp.net" }.name)
        cache = ChatDeskBridgeCacheOps.applyHistory(cache, "456@s.whatsapp.net", "", archived = false, pinned = 0, unread = 0, lastTimestamp = 5000L, messages = listOf(incoming("hist-3", "456@s.whatsapp.net", "Bob 的历史", 4000L, sender = "Bob"), incoming("hist-img", "456@s.whatsapp.net", "", 4500L, sender = "Bob").copy(msgType = "IMAGE")))
        val bob = cache.threads.first { it.jid == "456@s.whatsapp.net" }
        assertEquals("Bob", bob.name)
        assertEquals("[图片]", bob.lastText)
        assertEquals(0, bob.unread)
    }

    @Test fun pendingImageKeepsLocalPreviewAndMarksSentOrFailed() {
        var cache = ChatDeskBridgeCacheOps.appendPendingImage(ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-img-1", "/cache/out/a.jpg", "海边", 7000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("IMAGE", pending.msgType)
        assertEquals("/cache/out/a.jpg", pending.mediaPath)
        assertEquals("海边", pending.text)
        assertEquals("SENDING", pending.status)
        assertEquals("海边", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-img-1", "SENT", serverId = "img-srv-1")
        val sent = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("img-srv-1", sent.id)
        assertEquals("SENT", sent.status)
        assertEquals("/cache/out/a.jpg", sent.mediaPath)
        cache = ChatDeskBridgeCacheOps.appendPendingImage(cache, "123@s.whatsapp.net", "local-img-2", "/cache/out/b.jpg", "", 8000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-img-2", "FAILED", failure = "upload failed")
        val failed = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "local-img-2" }
        assertEquals("[图片]", failed.text)
        assertEquals("FAILED", failed.status)
        assertEquals("upload failed", failed.failure)
        assertEquals("/cache/out/b.jpg", failed.mediaPath)
    }

    @Test fun lidFallbackNamesAreFriendlyForUnresolvedContacts() {
        assertEquals("联系人 …740145", ChatDeskBridgeCacheOps.shortBridgeJid("70760223740145@lid"))
        val incoming = ChatDeskIncomingMessage("lid-1", "70760223740145@lid", "70760223740145@lid", "", false, 1000L, "你好", "TEXT", "999@s.whatsapp.net")
        val cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        assertEquals("联系人 …740145", cache.threads.single().name)
        assertEquals("你好", cache.threads.single().lastText)
    }

    @Test fun downloadedIncomingImageAttachesLocalPathToExistingLine() {
        val incoming = ChatDeskIncomingMessage("img-in-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 1000L, "", "IMAGE", "999@s.whatsapp.net")
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        assertEquals("[图片]", cache.messages["123@s.whatsapp.net"]!!.single().text)
        assertEquals("", cache.messages["123@s.whatsapp.net"]!!.single().mediaPath)
        cache = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "img-in-1", "/files/chatdesk_media/img-in-1.jpg")
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("IMAGE", line.msgType)
        assertEquals("/files/chatdesk_media/img-in-1.jpg", line.mediaPath)
        assertEquals("[图片]", line.text)
        val unchanged = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "unknown", "/tmp/x.jpg")
        assertEquals(cache, unchanged)
    }

    @Test fun pendingDocumentStoresFileMetadataAndStatus() {
        var cache = ChatDeskBridgeCacheOps.appendPendingDocument(
            ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-doc-1", "/cache/out/report.pdf", "report.pdf",
            "application/pdf", 20480L, "周报", 9000L
        )
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("DOCUMENT", pending.msgType)
        assertEquals("report.pdf", pending.fileName)
        assertEquals("application/pdf", pending.mimeType)
        assertEquals(20480L, pending.fileSize)
        assertEquals("/cache/out/report.pdf", pending.mediaPath)
        assertEquals("周报", pending.text)
        assertEquals("SENDING", pending.status)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-doc-1", "SENT", serverId = "doc-srv-1")
        val sent = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("doc-srv-1", sent.id)
        assertEquals("SENT", sent.status)
        assertEquals("report.pdf", sent.fileName)
        assertEquals(20480L, sent.fileSize)
        cache = ChatDeskBridgeCacheOps.appendPendingDocument(cache, "123@s.whatsapp.net", "local-doc-2", "/cache/out/a.bin", "a.bin", "application/octet-stream", 10L, "", 10000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-doc-2", "FAILED", failure = "upload failed")
        val failed = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "local-doc-2" }
        assertEquals("[文件] a.bin", failed.text)
        assertEquals("FAILED", failed.status)
        assertEquals("upload failed", failed.failure)
        assertEquals("a.bin", failed.fileName)
    }

    @Test fun realPushNameUpgradesFallbackThreadName() {
        val lid = "70760223740145@lid"
        val unnamed = ChatDeskIncomingMessage("lid-old", lid, lid, "", false, 1000L, "你好", "TEXT", "999@s.whatsapp.net")
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), unnamed)
        assertEquals("联系人 …740145", cache.threads.single().name)
        val named = ChatDeskIncomingMessage("lid-new", lid, lid, "Ctomall", false, 2000L, "新消息", "TEXT", "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, named)
        assertEquals("Ctomall", cache.threads.single().name)
        assertEquals("Ctomall", cache.messages[lid]!!.last().senderName)
        assertTrue(cache.messages[lid]!!.first().senderName.isBlank())
    }

    @Test fun contactNamesResolveLidThreadsExistingLinesAndFutureMessages() {
        val lid = "70760223740145@lid"
        var cache = ChatDeskBridgeCacheOps.ingest(
            ChatDeskBridgeCache(),
            ChatDeskIncomingMessage("lid-1", lid, lid, "", false, 1000L, "你好", "TEXT", "999@s.whatsapp.net")
        )
        assertEquals("联系人 …740145", cache.threads.single().name)
        val contact = ChatDeskBridgeEvent.ContactName(lid, "Ctomall")
        cache = ChatDeskBridgeCacheOps.applyContactNames(cache, listOf(contact))
        assertEquals("Ctomall", cache.threads.single().name)
        assertEquals("Ctomall", cache.messages[lid]!!.single().senderName)
        assertEquals("Ctomall", cache.contactNames[lid])
        cache = ChatDeskBridgeCacheOps.ingest(
            cache,
            ChatDeskIncomingMessage("lid-2", lid, lid, "", false, 2000L, "第二条", "TEXT", "999@s.whatsapp.net")
        )
        assertEquals("Ctomall", cache.threads.single().name)
        assertEquals("Ctomall", cache.messages[lid]!!.last().senderName)
        val unchanged = ChatDeskBridgeCacheOps.applyContactNames(cache, emptyList())
        assertEquals(cache, unchanged)
    }

    @Test fun identityMappingsMergePnAndLidThreadsWithoutLosingMessages() {
        val pn = "8613800000001@s.whatsapp.net"
        val lid = "70760223740145@lid"
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), ChatDeskIncomingMessage("pn-1", pn, pn, "Ctomall", false, 1000L, "更早", "TEXT", "999@s.whatsapp.net"))
        cache = ChatDeskBridgeCacheOps.ingest(cache, ChatDeskIncomingMessage("lid-1", lid, lid, "Ctomall", false, 2000L, "388999", "TEXT", "999@s.whatsapp.net"))
        assertEquals(2, cache.threads.size)
        cache = ChatDeskBridgeCacheOps.applyIdentityMappings(cache, listOf(ChatDeskBridgeEvent.JidAlias(pn, lid)))
        val thread = cache.threads.single()
        assertEquals(pn, thread.jid)
        assertEquals("Ctomall", thread.name)
        assertEquals("388999", thread.lastText)
        assertEquals(2000L, thread.lastTimestamp)
        assertEquals(2, thread.unread)
        assertEquals(listOf("pn-1", "lid-1"), cache.messages[pn]!!.map { it.id })
        assertTrue(cache.messages[pn]!!.all { it.chatJid == pn })
        assertFalse(cache.messages.containsKey(lid))
        assertEquals(pn, ChatDeskBridgeCacheOps.canonical(cache, lid))
        // Incoming, receipt and edit events using the old LID key still resolve to the merged PN thread.
        cache = ChatDeskBridgeCacheOps.ingest(cache, ChatDeskIncomingMessage("lid-2", lid, lid, "Ctomall", false, 3000L, "新消息", "TEXT", "999@s.whatsapp.net"))
        assertEquals(pn, cache.threads.single().jid)
        assertEquals(3, cache.messages[pn]!!.size)
        val outgoing = ChatDeskIncomingMessage("out-1", lid, lid, "我", true, 4000L, "已送达测试", "TEXT", "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, outgoing)
        cache = ChatDeskBridgeCacheOps.applyReceipt(cache, lid, listOf("out-1"), "DELIVERED")
        assertEquals("DELIVERED", cache.messages[pn]!!.first { it.id == "out-1" }.status)
        cache = ChatDeskBridgeCacheOps.applyRemoteEdit(cache, lid, "lid-1", "编辑后的内容")
        assertEquals("编辑后的内容", cache.messages[pn]!!.first { it.id == "lid-1" }.text)
    }

    @Test fun sameNamedPnAndLidThreadsStaySeparateUntilExplicitMappingArrives() {
        val pn = "8613800000002@s.whatsapp.net"
        val lid = "70760223740146@lid"
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), ChatDeskIncomingMessage("a-1", lid, lid, "Ctomall", false, 1000L, "6688896", "TEXT", "999@s.whatsapp.net"))
        cache = ChatDeskBridgeCacheOps.ingest(cache, ChatDeskIncomingMessage("a-2", pn, pn, "Ctomall", false, 2000L, "388999", "TEXT", "999@s.whatsapp.net"))
        assertEquals(2, cache.threads.size)
        // A display name is only a label, never proof that these two identifiers are the same person.
        val named = ChatDeskBridgeCacheOps.applyContactNames(cache, listOf(
            ChatDeskBridgeEvent.ContactName(lid, "Ctomall"), ChatDeskBridgeEvent.ContactName(pn, "Ctomall")
        ))
        assertEquals(2, named.threads.size)
        assertEquals(listOf("a-1"), named.messages[lid]!!.map { it.id })
        assertEquals(listOf("a-2"), named.messages[pn]!!.map { it.id })
        // Only an explicit PN<->LID mapping from the bridge may combine them.
        val reconciled = ChatDeskBridgeCacheOps.applyIdentityMappings(named, listOf(ChatDeskBridgeEvent.JidAlias(pn, lid)))
        assertEquals(1, reconciled.threads.size)
        assertEquals(pn, reconciled.threads.single().jid)
        assertEquals("388999", reconciled.threads.single().lastText)
        assertEquals(2, reconciled.threads.single().unread)
        assertEquals(listOf("a-1", "a-2"), reconciled.messages[pn]!!.map { it.id })
        // Different real names are also kept separate; grouping is by explicit identity only.
        val other = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), ChatDeskIncomingMessage("b-1", "70760223740147@lid", "70760223740147@lid", "Bob", false, 1000L, "hi", "TEXT", "999@s.whatsapp.net"))
        assertEquals(2, reconciled.copy(threads = reconciled.threads + other.threads, messages = reconciled.messages + other.messages).threads.size)
    }

    @Test fun pendingAudioStoresDurationPreviewAndStatus() {
        assertEquals("0:07", bridgeAudioDuration(7))
        assertEquals("1:05", bridgeAudioDuration(65))
        var cache = ChatDeskBridgeCacheOps.appendPendingAudio(ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-audio-1", "/cache/out/voice.m4a", 7, 11000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("AUDIO", pending.msgType)
        assertEquals(7, pending.durationSeconds)
        assertEquals("audio/mp4", pending.mimeType)
        assertEquals("[语音] 0:07", pending.text)
        assertEquals("/cache/out/voice.m4a", pending.mediaPath)
        assertEquals("SENDING", pending.status)
        assertEquals("[语音] 0:07", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-audio-1", "SENT", serverId = "audio-srv-1")
        val sent = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("audio-srv-1", sent.id)
        assertEquals("SENT", sent.status)
        assertEquals(7, sent.durationSeconds)
        assertEquals("/cache/out/voice.m4a", sent.mediaPath)
        cache = ChatDeskBridgeCacheOps.appendPendingAudio(cache, "123@s.whatsapp.net", "local-audio-2", "/cache/out/voice2.m4a", 2, 12000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-audio-2", "FAILED", failure = "audio failed")
        val failed = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "local-audio-2" }
        assertEquals("FAILED", failed.status)
        assertEquals("audio failed", failed.failure)
        assertEquals("[语音] 0:02", failed.text)
    }

    @Test fun incomingAudioKeepsDurationAndAttachesDownloadedPathForPlayback() {
        val incoming = ChatDeskIncomingMessage("voice-in-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 13000L, "", "AUDIO", "999@s.whatsapp.net", durationSeconds = 9)
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("AUDIO", line.msgType)
        assertEquals(9, line.durationSeconds)
        assertEquals("[语音] 0:09", line.text)
        assertEquals("[语音] 0:09", cache.threads.single().lastText)
        assertEquals("", line.mediaPath)
        cache = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "voice-in-1", "/files/chatdesk_media/voice-in-1.ogg")
        val downloaded = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("AUDIO", downloaded.msgType)
        assertEquals(9, downloaded.durationSeconds)
        assertEquals("/files/chatdesk_media/voice-in-1.ogg", downloaded.mediaPath)
        assertEquals("[语音] 0:09", downloaded.text)
        // History projection also carries duration into the preview.
        val historyMsg = ChatDeskIncomingMessage("voice-hist-1", "456@s.whatsapp.net", "456@s.whatsapp.net", "Bob", false, 14000L, "", "AUDIO", "999@s.whatsapp.net", durationSeconds = 65)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "456@s.whatsapp.net", "Bob", false, 0, 0, 14000L, listOf(historyMsg))
        assertEquals("[语音] 1:05", hist.threads.single().lastText)
        assertEquals(65, hist.messages["456@s.whatsapp.net"]!!.single().durationSeconds)
    }

    @Test fun incomingDocumentKeepsMetadataAndAttachesDownloadedPath() {
        val incoming = ChatDeskIncomingMessage(
            "doc-in-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 15000L, "", "DOCUMENT", "999@s.whatsapp.net",
            fileName = "季度报告.pdf", mimeType = "application/pdf", fileSize = 204800L
        )
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("DOCUMENT", line.msgType)
        assertEquals("季度报告.pdf", line.fileName)
        assertEquals("application/pdf", line.mimeType)
        assertEquals(204800L, line.fileSize)
        assertEquals("[文件] 季度报告.pdf", line.text)
        assertEquals("[文件] 季度报告.pdf", cache.threads.single().lastText)
        assertEquals("", line.mediaPath)
        cache = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "doc-in-1", "/files/chatdesk_media/doc-in-1_季度报告.pdf")
        val downloaded = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("/files/chatdesk_media/doc-in-1_季度报告.pdf", downloaded.mediaPath)
        assertEquals("DOCUMENT", downloaded.msgType)
        assertEquals("季度报告.pdf", downloaded.fileName)
        assertEquals(204800L, downloaded.fileSize)
        // History projection also carries document metadata into a readable preview.
        val historyDoc = incoming.copy(id = "doc-hist-1", chatJid = "456@s.whatsapp.net", timestamp = 16000L)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "456@s.whatsapp.net", "Bob", false, 0, 0, 16000L, listOf(historyDoc))
        assertEquals("[文件] 季度报告.pdf", hist.threads.single().lastText)
        assertEquals("季度报告.pdf", hist.messages["456@s.whatsapp.net"]!!.single().fileName)
    }

    @Test fun pendingVideoStoresDurationCaptionPathAndStatus() {
        var cache = ChatDeskBridgeCacheOps.appendPendingVideo(
            ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-video-1", "/cache/out/clip.mp4", 12,
            "video/mp4", "旅行片段", 17000L
        )
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("VIDEO", pending.msgType)
        assertEquals(12, pending.durationSeconds)
        assertEquals("video/mp4", pending.mimeType)
        assertEquals("/cache/out/clip.mp4", pending.mediaPath)
        assertEquals("旅行片段", pending.text)
        assertEquals("SENDING", pending.status)
        assertEquals("旅行片段", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-video-1", "SENT", serverId = "video-srv-1")
        val sent = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("video-srv-1", sent.id)
        assertEquals("SENT", sent.status)
        assertEquals(12, sent.durationSeconds)
        assertEquals("/cache/out/clip.mp4", sent.mediaPath)
        assertEquals("旅行片段", sent.text)
        cache = ChatDeskBridgeCacheOps.appendPendingVideo(cache, "123@s.whatsapp.net", "local-video-2", "/cache/out/clip2.mp4", 0, "", "", 18000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-video-2", "FAILED", failure = "upload failed")
        val failed = cache.messages["123@s.whatsapp.net"]!!.first { it.id == "local-video-2" }
        assertEquals("[视频]", failed.text)
        assertEquals("video/mp4", failed.mimeType)
        assertEquals("FAILED", failed.status)
        assertEquals("upload failed", failed.failure)
        val withDuration = ChatDeskBridgeCacheOps.appendPendingVideo(ChatDeskBridgeCache(), "456@s.whatsapp.net", "local-video-3", "/cache/out/clip3.mp4", 65, "video/mp4", "", 19000L)
        assertEquals("[视频] 1:05", withDuration.threads.single().lastText)
    }

    @Test fun incomingVideoKeepsDurationAndAttachesDownloadedPathForPlayback() {
        val incoming = ChatDeskIncomingMessage("video-in-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 20000L, "", "VIDEO", "999@s.whatsapp.net", durationSeconds = 15)
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("VIDEO", line.msgType)
        assertEquals(15, line.durationSeconds)
        assertEquals("[视频] 0:15", line.text)
        assertEquals("[视频] 0:15", cache.threads.single().lastText)
        assertEquals("", line.mediaPath)
        cache = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "video-in-1", "/files/chatdesk_media/video-in-1.mp4")
        val downloaded = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("VIDEO", downloaded.msgType)
        assertEquals(15, downloaded.durationSeconds)
        assertEquals("/files/chatdesk_media/video-in-1.mp4", downloaded.mediaPath)
        assertEquals("[视频] 0:15", downloaded.text)
        // History projection carries video duration into the preview; no duration keeps the plain placeholder.
        val historyVideo = incoming.copy(id = "video-hist-1", chatJid = "456@s.whatsapp.net", timestamp = 21000L, durationSeconds = 65)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "456@s.whatsapp.net", "Bob", false, 0, 0, 21000L, listOf(historyVideo, incoming.copy(id = "video-hist-2", chatJid = "456@s.whatsapp.net", timestamp = 5000L, durationSeconds = 0)))
        assertEquals("[视频] 1:05", hist.threads.single().lastText)
        assertEquals(65, hist.messages["456@s.whatsapp.net"]!!.first { it.id == "video-hist-1" }.durationSeconds)
        assertEquals("[视频]", hist.messages["456@s.whatsapp.net"]!!.first { it.id == "video-hist-2" }.text)
    }

    @Test fun openingChatClearsOnlyThatThreadsLocalUnreadAndResolvesAliases() {
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("u-1", "123@s.whatsapp.net", "一", 1000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("u-2", "123@s.whatsapp.net", "二", 2000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("u-3", "456@s.whatsapp.net", "别处", 3000L))
        assertEquals(2, cache.threads.first { it.jid == "123@s.whatsapp.net" }.unread)
        assertEquals(1, cache.threads.first { it.jid == "456@s.whatsapp.net" }.unread)
        val unchanged = ChatDeskBridgeCacheOps.markThreadRead(cache, "123@s.whatsapp.net")
        assertEquals(0, unchanged.threads.first { it.jid == "123@s.whatsapp.net" }.unread)
        assertEquals(1, unchanged.threads.first { it.jid == "456@s.whatsapp.net" }.unread)
        // A subsequent local read of the same thread is a no-op (no needless cache write).
        assertEquals(unchanged, ChatDeskBridgeCacheOps.markThreadRead(unchanged, "123@s.whatsapp.net"))
        // Unread clear works through a LID alias to the merged PN thread key.
        val pn = "8613800000003@s.whatsapp.net"
        val lid = "70760223740148@lid"
        var merged = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("m-1", lid, "未读", 1000L))
        merged = ChatDeskBridgeCacheOps.applyIdentityMappings(merged, listOf(ChatDeskBridgeEvent.JidAlias(pn, lid)))
        assertEquals(1, merged.threads.single().unread)
        val read = ChatDeskBridgeCacheOps.markThreadRead(merged, lid)
        assertEquals(0, read.threads.single().unread)
        assertEquals(pn, read.threads.single().jid)
    }

    @Test fun incomingStickerGetsPlaceholderThenLocalPathAfterDownload() {
        val incoming = ChatDeskIncomingMessage("sticker-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 22000L, "", "STICKER", "999@s.whatsapp.net")
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("STICKER", pending.msgType)
        assertEquals("[贴纸]", pending.text)
        assertEquals("", pending.mediaPath)
        assertEquals("[贴纸]", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.applyMediaDownloaded(cache, "123@s.whatsapp.net", "sticker-1", "/files/chatdesk_media/sticker-1.webp")
        val downloaded = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("STICKER", downloaded.msgType)
        assertEquals("[贴纸]", downloaded.text)
        assertEquals("/files/chatdesk_media/sticker-1.webp", downloaded.mediaPath)
        assertEquals("[贴纸]", cache.threads.single().lastText)
    }

    @Test fun incomingLocationKeepsCoordinatesAndNamedPreview() {
        val incoming = ChatDeskIncomingMessage(
            "loc-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 23000L, "", "LOCATION", "999@s.whatsapp.net",
            locationName = "西湖", locationAddress = "杭州市西湖区", latitude = 30.25, longitude = 120.15
        )
        val cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("LOCATION", line.msgType)
        assertEquals("西湖", line.locationName)
        assertEquals("杭州市西湖区", line.locationAddress)
        assertEquals(30.25, line.latitude, 0.0001)
        assertEquals(120.15, line.longitude, 0.0001)
        assertEquals("[位置] 西湖", line.text)
        assertEquals("[位置] 西湖", cache.threads.single().lastText)
        val unnamed = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming.copy(id = "loc-2", locationName = ""))
        assertEquals("[位置]", unnamed.threads.single().lastText)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "456@s.whatsapp.net", "Bob", false, 0, 0, 24000L, listOf(incoming.copy(id = "loc-hist", chatJid = "456@s.whatsapp.net")))
        assertEquals("[位置] 西湖", hist.threads.single().lastText)
        assertEquals(30.25, hist.messages["456@s.whatsapp.net"]!!.single().latitude, 0.0001)
    }

    @Test fun incomingContactKeepsNamePhoneAndPreview() {
        val incoming = ChatDeskIncomingMessage(
            "contact-1", "123@s.whatsapp.net", "123@s.whatsapp.net", "Alice", false, 25000L, "", "CONTACT", "999@s.whatsapp.net",
            contactName = "张三", contactPhone = "+8613800000000"
        )
        val cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming)
        val line = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("CONTACT", line.msgType)
        assertEquals("张三", line.contactName)
        assertEquals("+8613800000000", line.contactPhone)
        assertEquals("[联系人] 张三", line.text)
        assertEquals("[联系人] 张三", cache.threads.single().lastText)
        val unnamed = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming.copy(id = "contact-2", contactName = ""))
        assertEquals("[联系人]", unnamed.threads.single().lastText)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "456@s.whatsapp.net", "Bob", false, 0, 0, 26000L, listOf(incoming.copy(id = "contact-hist", chatJid = "456@s.whatsapp.net")))
        assertEquals("[联系人] 张三", hist.threads.single().lastText)
        assertEquals("+8613800000000", hist.messages["456@s.whatsapp.net"]!!.single().contactPhone)
    }

    @Test fun failedOutgoingCanBeResetForManualRetryInPlace() {
        var cache = ChatDeskBridgeCacheOps.appendPending(ChatDeskBridgeCache(), "123@s.whatsapp.net", "重试文本", "local-100", 30000L)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-100", "FAILED", failure = "原生发送失败")
        val failed = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("local-100", failed.id)
        assertEquals("FAILED", failed.status)
        val retrying = ChatDeskBridgeCacheOps.markRetrying(cache, "123@s.whatsapp.net", "local-100")
        val pending = retrying.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("SENDING", pending.status)
        assertEquals("", pending.failure)
        assertEquals("local-100", pending.id)
        assertEquals("重试文本", pending.text)
        // Success replaces the local id with the server id as usual.
        val sent = ChatDeskBridgeCacheOps.mark(retrying, "123@s.whatsapp.net", "local-100", "SENT", serverId = "srv-100")
        assertEquals("srv-100", sent.messages["123@s.whatsapp.net"]!!.single().id)
        // Only FAILED outgoing lines are eligible; incoming or already-sent lines stay unchanged.
        assertEquals(sent, ChatDeskBridgeCacheOps.markRetrying(sent, "123@s.whatsapp.net", "srv-100"))
        var other = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("in-1", "456@s.whatsapp.net", "收到", 31000L))
        assertEquals(other, ChatDeskBridgeCacheOps.markRetrying(other, "456@s.whatsapp.net", "in-1"))
        // Failed media keeps its local file path/duration/caption through a retry reset.
        var media = ChatDeskBridgeCacheOps.appendPendingImage(ChatDeskBridgeCache(), "789@s.whatsapp.net", "local-img-9", "/cache/out/a.jpg", "说明", 32000L)
        media = ChatDeskBridgeCacheOps.mark(media, "789@s.whatsapp.net", "local-img-9", "FAILED", failure = "upload failed")
        val retryMedia = ChatDeskBridgeCacheOps.markRetrying(media, "789@s.whatsapp.net", "local-img-9")
        val line = retryMedia.messages["789@s.whatsapp.net"]!!.single()
        assertEquals("SENDING", line.status)
        assertEquals("/cache/out/a.jpg", line.mediaPath)
        assertEquals("说明", line.text)
        assertEquals("IMAGE", line.msgType)
        assertEquals("", line.failure)
        other = other.copy()
    }

    @Test fun pendingLocationStoresCoordinatesNameAndSupportsRetryReset() {
        var cache = ChatDeskBridgeCacheOps.appendPendingLocation(ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-location-1", 30.25, 120.15, "我的位置", 33000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("LOCATION", pending.msgType)
        assertEquals("我的位置", pending.locationName)
        assertEquals(30.25, pending.latitude, 0.0001)
        assertEquals(120.15, pending.longitude, 0.0001)
        assertEquals("[位置] 我的位置", pending.text)
        assertEquals("SENDING", pending.status)
        assertTrue(pending.fromMe)
        assertEquals("[位置] 我的位置", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-location-1", "FAILED", failure = "位置发送失败")
        val retrying = ChatDeskBridgeCacheOps.markRetrying(cache, "123@s.whatsapp.net", "local-location-1")
        val reset = retrying.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("SENDING", reset.status)
        assertEquals("", reset.failure)
        assertEquals(30.25, reset.latitude, 0.0001)
        assertEquals(120.15, reset.longitude, 0.0001)
        assertEquals("我的位置", reset.locationName)
        val sent = ChatDeskBridgeCacheOps.mark(retrying, "123@s.whatsapp.net", "local-location-1", "SENT", serverId = "loc-srv-1")
        val done = sent.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("loc-srv-1", done.id)
        assertEquals("SENT", done.status)
        assertEquals(30.25, done.latitude, 0.0001)
        assertEquals("LOCATION", done.msgType)
        val fallback = ChatDeskBridgeCacheOps.appendPendingLocation(ChatDeskBridgeCache(), "456@s.whatsapp.net", "local-location-2", 1.0, 2.0, "  ", 34000L)
        assertEquals("[位置] 我的位置", fallback.threads.single().lastText)
        assertEquals("我的位置", fallback.messages["456@s.whatsapp.net"]!!.single().locationName)
    }

    @Test fun pendingContactCardStoresNamePhoneAndSupportsRetryReset() {
        var cache = ChatDeskBridgeCacheOps.appendPendingContact(ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-contact-1", "张三", "+8613800000000", 35000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("CONTACT", pending.msgType)
        assertEquals("张三", pending.contactName)
        assertEquals("+8613800000000", pending.contactPhone)
        assertEquals("[联系人] 张三", pending.text)
        assertEquals("SENDING", pending.status)
        assertTrue(pending.fromMe)
        assertEquals("[联系人] 张三", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-contact-1", "FAILED", failure = "联系人名片发送失败")
        val retrying = ChatDeskBridgeCacheOps.markRetrying(cache, "123@s.whatsapp.net", "local-contact-1")
        val reset = retrying.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("SENDING", reset.status)
        assertEquals("", reset.failure)
        assertEquals("张三", reset.contactName)
        assertEquals("+8613800000000", reset.contactPhone)
        val sent = ChatDeskBridgeCacheOps.mark(retrying, "123@s.whatsapp.net", "local-contact-1", "SENT", serverId = "contact-srv-1")
        val done = sent.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("contact-srv-1", done.id)
        assertEquals("SENT", done.status)
        assertEquals("张三", done.contactName)
        assertEquals("+8613800000000", done.contactPhone)
        assertEquals("CONTACT", done.msgType)
        val rejected = ChatDeskBridgeCacheOps.appendPendingContact(ChatDeskBridgeCache(), "456@s.whatsapp.net", "local-contact-2", "  ", "", 36000L)
        assertTrue(rejected == ChatDeskBridgeCache())
        val nameOnly = ChatDeskBridgeCacheOps.appendPendingContact(ChatDeskBridgeCache(), "456@s.whatsapp.net", "local-contact-3", "李四", "", 37000L)
        val noPhone = nameOnly.messages["456@s.whatsapp.net"]!!.single()
        assertEquals("李四", noPhone.contactName)
        assertEquals("", noPhone.contactPhone)
        assertEquals("[联系人] 李四", nameOnly.threads.single().lastText)
    }

    @Test fun pendingPollStoresQuestionOptionsAndSupportsRetryReset() {
        var cache = ChatDeskBridgeCacheOps.appendPendingPoll(ChatDeskBridgeCache(), "123@s.whatsapp.net", "local-poll-1", "周末去哪？", listOf("西湖", "灵隐寺"), 1, 38000L)
        val pending = cache.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("POLL", pending.msgType)
        assertEquals("周末去哪？", pending.pollQuestion)
        assertEquals(listOf("西湖", "灵隐寺"), pending.pollOptions)
        assertEquals(1, pending.pollSelectable)
        assertEquals("[投票] 周末去哪？", pending.text)
        assertEquals("SENDING", pending.status)
        assertTrue(pending.fromMe)
        assertEquals("[投票] 周末去哪？", cache.threads.single().lastText)
        cache = ChatDeskBridgeCacheOps.mark(cache, "123@s.whatsapp.net", "local-poll-1", "FAILED", failure = "投票发送失败")
        val retrying = ChatDeskBridgeCacheOps.markRetrying(cache, "123@s.whatsapp.net", "local-poll-1")
        val reset = retrying.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("SENDING", reset.status)
        assertEquals("", reset.failure)
        assertEquals("周末去哪？", reset.pollQuestion)
        assertEquals(listOf("西湖", "灵隐寺"), reset.pollOptions)
        val sent = ChatDeskBridgeCacheOps.mark(retrying, "123@s.whatsapp.net", "local-poll-1", "SENT", serverId = "poll-srv-1")
        val done = sent.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("poll-srv-1", done.id)
        assertEquals("SENT", done.status)
        assertEquals("POLL", done.msgType)
        assertEquals(listOf("西湖", "灵隐寺"), done.pollOptions)
        // Validation: need a question and at least two options; selectable count is clamped.
        assertTrue(ChatDeskBridgeCacheOps.appendPendingPoll(ChatDeskBridgeCache(), "456@s.whatsapp.net", "bad-1", "Q", listOf("only"), 1, 39000L) == ChatDeskBridgeCache())
        assertTrue(ChatDeskBridgeCacheOps.appendPendingPoll(ChatDeskBridgeCache(), "456@s.whatsapp.net", "bad-2", "  ", listOf("A", "B"), 1, 39000L) == ChatDeskBridgeCache())
        val multi = ChatDeskBridgeCacheOps.appendPendingPoll(ChatDeskBridgeCache(), "456@s.whatsapp.net", "poll-multi", " 多选 ", listOf(" A ", "", "B", "C"), 9, 40000L)
        val m = multi.messages["456@s.whatsapp.net"]!!.single()
        assertEquals("多选", m.pollQuestion)
        assertEquals(listOf("A", "B", "C"), m.pollOptions)
        assertEquals(3, m.pollSelectable)
        assertEquals("[投票] 多选", multi.threads.single().lastText)
        // Incoming/history poll projection keeps question/options and marked preview.
        val incomingPoll = ChatDeskIncomingMessage("poll-in-1", "789@s.whatsapp.net", "789@s.whatsapp.net", "Alice", false, 41000L, "", "POLL", "999@s.whatsapp.net", pollQuestion = "午餐？", pollOptions = listOf("面", "饭"), pollSelectable = 1)
        val ingested = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incomingPoll)
        assertEquals("[投票] 午餐？", ingested.threads.single().lastText)
        assertEquals(listOf("面", "饭"), ingested.messages["789@s.whatsapp.net"]!!.single().pollOptions)
        val hist = ChatDeskBridgeCacheOps.applyHistory(ChatDeskBridgeCache(), "789@s.whatsapp.net", "Alice", false, 0, 0, 41000L, listOf(incomingPoll))
        assertEquals("[投票] 午餐？", hist.threads.single().lastText)
        assertEquals("午餐？", hist.messages["789@s.whatsapp.net"]!!.single().pollQuestion)
    }

    @Test fun unreadIncomingIdsAccumulateOnlyForInboundAndClearOnReadOrMerge() {
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("r-1", "123@s.whatsapp.net", "一", 1000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("r-2", "123@s.whatsapp.net", "二", 2000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("r-me", "123@s.whatsapp.net", "我发的", 2500L, fromMe = true))
        val thread = cache.threads.single()
        assertEquals(2, thread.unread)
        assertEquals(listOf("r-1", "r-2"), thread.unreadIds)
        val read = ChatDeskBridgeCacheOps.markThreadRead(cache, "123@s.whatsapp.net")
        assertEquals(0, read.threads.single().unread)
        assertTrue(read.threads.single().unreadIds.isEmpty())
        // Pending sends in the same thread must not wipe unread ids.
        val pending = ChatDeskBridgeCacheOps.appendPending(cache, "123@s.whatsapp.net", "回复", "local-1", 3000L)
        assertEquals(listOf("r-1", "r-2"), pending.threads.single().unreadIds)
        assertEquals(2, pending.threads.single().unread)
        // Alias merge unions the pending ids; clearing the merged thread clears them all.
        val pn = "8613800000004@s.whatsapp.net"
        val lid = "70760223740149@lid"
        var merged = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("m-pn", pn, "PN 未读", 1000L))
        merged = ChatDeskBridgeCacheOps.ingest(merged, incoming("m-lid", lid, "LID 未读", 2000L))
        merged = ChatDeskBridgeCacheOps.applyIdentityMappings(merged, listOf(ChatDeskBridgeEvent.JidAlias(pn, lid)))
        assertEquals(setOf("m-pn", "m-lid"), merged.threads.single().unreadIds.toSet())
        val mergedRead = ChatDeskBridgeCacheOps.markThreadRead(merged, lid)
        assertTrue(mergedRead.threads.single().unreadIds.isEmpty())
        assertEquals(0, mergedRead.threads.single().unread)
    }

    @Test fun groupReadReceiptEntriesResolveIncomingSendersOnly() {
        val group = "120363000000001@g.us"
        val alice = ChatDeskIncomingMessage("g-1", group, "111@s.whatsapp.net", "Alice", false, 1000L, "大家好", "TEXT", "999@s.whatsapp.net")
        val bob = ChatDeskIncomingMessage("g-2", group, "222@s.whatsapp.net", "Bob", false, 2000L, "收到", "TEXT", "999@s.whatsapp.net")
        val mine = ChatDeskIncomingMessage("g-me", group, "999@s.whatsapp.net", "我", true, 3000L, "我发的", "TEXT", "999@s.whatsapp.net")
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), alice)
        cache = ChatDeskBridgeCacheOps.ingest(cache, bob)
        cache = ChatDeskBridgeCacheOps.ingest(cache, mine)
        val thread = cache.threads.single()
        assertEquals(listOf("g-1", "g-2"), thread.unreadIds)
        val entries = ChatDeskBridgeCacheOps.readReceiptEntries(cache, group, thread.unreadIds + listOf("local-x", "missing", "g-me", "g-1"))
        assertEquals(listOf("g-1" to "111@s.whatsapp.net", "g-2" to "222@s.whatsapp.net"), entries)
        // Deleted/revoked incoming lines are not included; outgoing lines are never included.
        val revoked = ChatDeskBridgeCacheOps.applyRemoteRevoke(cache, group, "g-2")
        assertEquals(listOf("g-1" to "111@s.whatsapp.net"), ChatDeskBridgeCacheOps.readReceiptEntries(revoked, group, listOf("g-1", "g-2", "g-me")))
        // Empty/whitespace-only ids and DM threads produce no group entries for outgoing messages.
        assertTrue(ChatDeskBridgeCacheOps.readReceiptEntries(cache, group, listOf(" ", "local-1")).isEmpty())
        val dm = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("dm-1", "123@s.whatsapp.net", "hi", 4000L, fromMe = true))
        assertTrue(ChatDeskBridgeCacheOps.readReceiptEntries(dm, "123@s.whatsapp.net", listOf("dm-1")).isEmpty())
    }

    @Test fun playedReceiptTargetsReceivedAudioOnceAndCarriesGroupSender() {
        val dm = "123@s.whatsapp.net"
        val incomingAudio = ChatDeskIncomingMessage("voice-dm-1", dm, dm, "Alice", false, 50000L, "", "AUDIO", "999@s.whatsapp.net", durationSeconds = 8)
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incomingAudio)
        assertEquals("voice-dm-1" to "", ChatDeskBridgeCacheOps.playedReceiptTarget(cache, dm, "voice-dm-1"))
        val sent = ChatDeskBridgeCacheOps.markPlayedSent(cache, dm, "voice-dm-1")
        assertTrue(sent.messages[dm]!!.single().playedSent)
        assertTrue(ChatDeskBridgeCacheOps.playedReceiptTarget(sent, dm, "voice-dm-1") == null)
        assertEquals(sent, ChatDeskBridgeCacheOps.markPlayedSent(sent, dm, "voice-dm-1"))
        // Outgoing audio, images, local ids and unknown ids are not eligible.
        cache = ChatDeskBridgeCacheOps.appendPendingAudio(cache, dm, "local-audio-1", "/tmp/a.m4a", 3, 51000L)
        assertTrue(ChatDeskBridgeCacheOps.playedReceiptTarget(cache, dm, "local-audio-1") == null)
        assertTrue(ChatDeskBridgeCacheOps.markPlayedSent(cache, dm, "local-audio-1").messages[dm]!!.first { it.id == "local-audio-1" }.playedSent.not())
        assertTrue(ChatDeskBridgeCacheOps.playedReceiptTarget(cache, dm, "missing") == null)
        val image = ChatDeskIncomingMessage("img-dm-1", dm, dm, "Alice", false, 52000L, "", "IMAGE", "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, image)
        assertTrue(ChatDeskBridgeCacheOps.playedReceiptTarget(cache, dm, "img-dm-1") == null)
        // Group audio uses the sender JID as participant; missing sender is not eligible.
        val group = "120363000000002@g.us"
        val groupAudio = ChatDeskIncomingMessage("voice-g-1", group, "222@s.whatsapp.net", "Bob", false, 53000L, "", "AUDIO", "999@s.whatsapp.net", durationSeconds = 4)
        var groupCache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), groupAudio)
        assertEquals("voice-g-1" to "222@s.whatsapp.net", ChatDeskBridgeCacheOps.playedReceiptTarget(groupCache, group, "voice-g-1"))
        val noSender = ChatDeskIncomingMessage("voice-g-2", group, "", "未知", false, 54000L, "", "AUDIO", "999@s.whatsapp.net", durationSeconds = 4)
        groupCache = ChatDeskBridgeCacheOps.ingest(groupCache, noSender)
        assertTrue(ChatDeskBridgeCacheOps.playedReceiptTarget(groupCache, group, "voice-g-2") == null)
        // Retry reset and mark SENT keep playedSent untouched (false until actually played).
        val retried = ChatDeskBridgeCacheOps.markRetrying(cache, dm, "local-audio-1")
        assertFalse(retried.messages[dm]!!.first { it.id == "local-audio-1" }.playedSent)
    }

    @Test fun draftsAreStoredPerCanonicalChatPreservedIndependentlyAndCleared() {
        var cache = ChatDeskBridgeCacheOps.setDraft(ChatDeskBridgeCache(), "123@s.whatsapp.net", "还没写完的草稿")
        assertEquals("还没写完的草稿", cache.drafts["123@s.whatsapp.net"])
        assertEquals(cache, ChatDeskBridgeCacheOps.setDraft(cache, "123@s.whatsapp.net", "还没写完的草稿"))
        cache = ChatDeskBridgeCacheOps.setDraft(cache, "456@s.whatsapp.net", "另一个会话")
        assertEquals(2, cache.drafts.size)
        // Updating one chat draft does not affect another.
        cache = ChatDeskBridgeCacheOps.setDraft(cache, "123@s.whatsapp.net", "更新后的草稿")
        assertEquals("更新后的草稿", cache.drafts["123@s.whatsapp.net"])
        assertEquals("另一个会话", cache.drafts["456@s.whatsapp.net"])
        // LID and PN drafts share the canonical chat key after an alias is known.
        val pn = "8613800000005@s.whatsapp.net"
        val lid = "70760223740150@lid"
        cache = ChatDeskBridgeCacheOps.applyIdentityMappings(cache, listOf(ChatDeskBridgeEvent.JidAlias(pn, lid)))
        cache = ChatDeskBridgeCacheOps.setDraft(cache, lid, "通过 LID 保存")
        assertEquals("通过 LID 保存", cache.drafts[pn])
        assertFalse(cache.drafts.containsKey(lid))
        assertEquals("通过 LID 保存", ChatDeskBridgeCacheOps.setDraft(cache, pn, "通过 LID 保存").drafts[pn])
        // Whitespace-only clears the draft; existing cache is returned when already empty; long text is capped.
        cache = ChatDeskBridgeCacheOps.setDraft(cache, pn, "   ")
        assertFalse(cache.drafts.containsKey(pn) || cache.drafts.containsKey(lid))
        assertEquals("另一个会话", cache.drafts["456@s.whatsapp.net"])
        val cleared = ChatDeskBridgeCacheOps.setDraft(cache, "456@s.whatsapp.net", "")
        assertEquals(setOf("123@s.whatsapp.net"), cleared.drafts.keys)
        assertEquals(cleared, ChatDeskBridgeCacheOps.setDraft(cleared, "456@s.whatsapp.net", ""))
        val long = ChatDeskBridgeCacheOps.setDraft(ChatDeskBridgeCache(), "789@s.whatsapp.net", "x".repeat(5000))
        assertEquals(4000, long.drafts["789@s.whatsapp.net"]!!.length)
    }

    @Test fun changingOwningAccountStartsFreshCacheAndSameAccountKeepsData() {
        val accountA = "999@s.whatsapp.net"
        val accountB = "888@s.whatsapp.net"
        var cache = ChatDeskBridgeCache(ownJid = accountA)
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("old-1", "123@s.whatsapp.net", "旧账号消息", 1000L))
        cache = ChatDeskBridgeCacheOps.setDraft(cache, "123@s.whatsapp.net", "旧账号草稿")
        cache = ChatDeskBridgeCacheOps.applyIdentityMappings(cache, listOf(ChatDeskBridgeEvent.JidAlias("123@s.whatsapp.net", "12300@lid")))
        cache = ChatDeskBridgeCacheOps.applyContactNames(cache, listOf(ChatDeskBridgeEvent.ContactName("123@s.whatsapp.net", "旧账号联系人")))
        assertEquals(cache, ChatDeskBridgeCacheOps.applyOwnJid(cache, accountA))
        assertEquals(cache, ChatDeskBridgeCacheOps.applyOwnJid(cache, "  "))
        val switched = ChatDeskBridgeCacheOps.applyOwnJid(cache, accountB)
        assertEquals(accountB, switched.ownJid)
        assertTrue(switched.threads.isEmpty() && switched.messages.isEmpty())
        assertTrue(switched.drafts.isEmpty() && switched.contactNames.isEmpty() && switched.jidAliases.isEmpty())
        assertEquals(switched, ChatDeskBridgeCacheOps.applyOwnJid(switched, accountB))
        // A first message from another owning account must not leak into the previous account's cache.
        val incomingFromB = ChatDeskIncomingMessage("new-1", "456@s.whatsapp.net", "456@s.whatsapp.net", "新账号联系人", false, 2000L, "新账号消息", "TEXT", accountB)
        val resetByEvent = ChatDeskBridgeCacheOps.ingest(cache, incomingFromB)
        assertEquals(accountB, resetByEvent.ownJid)
        assertEquals(listOf("456@s.whatsapp.net"), resetByEvent.threads.map { it.jid })
        assertTrue(resetByEvent.drafts.isEmpty() && resetByEvent.contactNames.isEmpty())
    }

    @Test fun confirmedChatActionsUpdateProjectionOrderAndPreserveOtherThreadData() {
        val a = "111@s.whatsapp.net"
        val b = "222@s.whatsapp.net"
        var cache = ChatDeskBridgeCache(ownJid = "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("a1", a, "A 消息", 1000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("b1", b, "B 消息", 2000L))
        cache = ChatDeskBridgeCacheOps.setDraft(cache, a, "给 A 的草稿")
        val originalA = cache.threads.first { it.jid == a }
        assertEquals(listOf(b, a), ChatDeskThreadListPolicy.visibleThreads(cache, "", { it }, archivedOnly = false).map { it.jid })
        var next = ChatDeskBridgeCacheOps.applyChatAction(cache, a, "pin")
        assertEquals(listOf(a, b), ChatDeskThreadListPolicy.visibleThreads(next, "", { it }, archivedOnly = false).map { it.jid })
        assertEquals(1, next.threads.first { it.jid == a }.pinned)
        assertEquals("给 A 的草稿", next.drafts[a])
        assertEquals(cache.messages, next.messages)
        next = ChatDeskBridgeCacheOps.applyChatAction(next, a, "MUTE")
        assertTrue(next.threads.first { it.jid == a }.muted)
        assertEquals(1, next.threads.first { it.jid == a }.pinned)
        next = ChatDeskBridgeCacheOps.applyChatAction(next, a, "archive")
        assertTrue(next.threads.first { it.jid == a }.archived)
        assertEquals(listOf(b), ChatDeskThreadListPolicy.visibleThreads(next, "", { it }, archivedOnly = false).map { it.jid })
        assertEquals(listOf(a), ChatDeskThreadListPolicy.visibleThreads(next, "", { it }, archivedOnly = true).map { it.jid })
        next = ChatDeskBridgeCacheOps.applyChatAction(next, a, "unarchive")
        assertTrue(!next.threads.first { it.jid == a }.archived)
        next = ChatDeskBridgeCacheOps.applyChatAction(next, a, "unmute")
        assertTrue(!next.threads.first { it.jid == a }.muted)
        next = ChatDeskBridgeCacheOps.applyChatAction(next, a, "unpin")
        val restoredA = next.threads.first { it.jid == a }
        assertEquals(0, restoredA.pinned)
        assertEquals(originalA.lastText, restoredA.lastText)
        assertEquals(originalA.lastTimestamp, restoredA.lastTimestamp)
        assertEquals(originalA.unread, restoredA.unread)
        assertEquals(listOf(b, a), ChatDeskThreadListPolicy.visibleThreads(next, "", { it }, archivedOnly = false).map { it.jid })
        // Unknown actions, missing threads and already-satisfied states are no-ops; never optimistically mutate.
        assertEquals(next, ChatDeskBridgeCacheOps.applyChatAction(next, a, "delete-everything"))
        assertEquals(next, ChatDeskBridgeCacheOps.applyChatAction(next, "404@s.whatsapp.net", "archive"))
        assertEquals(next, ChatDeskBridgeCacheOps.applyChatAction(next, a, "unpin"))
    }

    @Test fun confirmedBlockStateUpdatesOnlyTargetThreadAndPreservesEverythingElse() {
        val pn = "111@s.whatsapp.net"
        val other = "222@s.whatsapp.net"
        var cache = ChatDeskBridgeCache(ownJid = "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("b1", pn, "你好", 1000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("b2", other, "别的会话", 2000L))
        cache = ChatDeskBridgeCacheOps.setDraft(cache, pn, "草稿保留")
        val before = cache.threads.first { it.jid == pn }
        assertFalse(before.blocked)
        val blocked = ChatDeskBridgeCacheOps.applyBlockState(cache, pn, true)
        assertTrue(blocked.threads.first { it.jid == pn }.blocked)
        assertFalse(blocked.threads.first { it.jid == other }.blocked)
        val after = blocked.threads.first { it.jid == pn }
        assertEquals(before.lastText, after.lastText)
        assertEquals(before.lastTimestamp, after.lastTimestamp)
        assertEquals(before.unread, after.unread)
        assertEquals(before.pinned, after.pinned)
        assertEquals(before.archived, after.archived)
        assertEquals(before.muted, after.muted)
        assertEquals("草稿保留", blocked.drafts[pn])
        assertEquals(cache.messages, blocked.messages)
        // Same state or unknown chat is a no-op; unblocking only clears blocked.
        assertEquals(blocked, ChatDeskBridgeCacheOps.applyBlockState(blocked, pn, true))
        assertEquals(blocked, ChatDeskBridgeCacheOps.applyBlockState(blocked, "404@s.whatsapp.net", true))
        val unblocked = ChatDeskBridgeCacheOps.applyBlockState(blocked, pn, false)
        assertFalse(unblocked.threads.first { it.jid == pn }.blocked)
        assertEquals("草稿保留", unblocked.drafts[pn])
        assertEquals(blocked.messages, unblocked.messages)
    }

    @Test fun interruptedLocalSendsAreRecoveredOnRestartWithoutTouchingOtherMessages() {
        val dm = "123@s.whatsapp.net"
        var cache = ChatDeskBridgeCache(ownJid = "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.appendPending(cache, dm, "没发出的文字", "local-text-1", 1000L)
        cache = ChatDeskBridgeCacheOps.appendPendingImage(cache, dm, "local-img-1", "/cache/a.jpg", "说明", 2000L)
        cache = ChatDeskBridgeCacheOps.appendPendingAudio(cache, dm, "local-audio-1", "/cache/a.m4a", 5, 2500L)
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("in-1", dm, "收到的消息", 3000L))
        val other = "222@s.whatsapp.net"
        var otherCache = ChatDeskBridgeCacheOps.appendPending(cache, other, "已发出的文字", "local-text-2", 4000L)
        otherCache = ChatDeskBridgeCacheOps.mark(otherCache, other, "local-text-2", "SENT", serverId = "srv-2")
        val beforeThreads = otherCache.threads
        val recovered = ChatDeskBridgeCacheOps.recoverInterruptedSends(otherCache)
        val pending = recovered.messages[dm]!!.first { it.id == "local-text-1" }
        assertEquals("FAILED", pending.status)
        assertTrue(pending.failure.contains("发送已中断"))
        assertTrue(pending.failure.contains("重发可能重复"))
        assertEquals("FAILED", recovered.messages[dm]!!.first { it.id == "local-img-1" }.status)
        assertEquals("FAILED", recovered.messages[dm]!!.first { it.id == "local-audio-1" }.status)
        assertEquals("/cache/a.jpg", recovered.messages[dm]!!.first { it.id == "local-img-1" }.mediaPath)
        assertEquals("/cache/a.m4a", recovered.messages[dm]!!.first { it.id == "local-audio-1" }.mediaPath)
        assertEquals("收到的消息", recovered.messages[dm]!!.first { it.id == "in-1" }.text)
        assertEquals("SENT", recovered.messages[other]!!.single { it.id == "srv-2" }.status)
        assertEquals("srv-2", recovered.messages[other]!!.single { it.id == "srv-2" }.id)
        assertEquals(beforeThreads, recovered.threads)
        // Recovery is idempotent: already FAILED lines are not changed again.
        assertEquals(recovered, ChatDeskBridgeCacheOps.recoverInterruptedSends(recovered))
        // Retried recovery rows can be reset to SENDING by the normal markRetrying flow.
        val retry = ChatDeskBridgeCacheOps.markRetrying(recovered, dm, "local-text-1")
        assertEquals("SENDING", retry.messages[dm]!!.first { it.id == "local-text-1" }.status)
        assertTrue(retry.messages[dm]!!.first { it.id == "local-text-1" }.failure.isEmpty())
    }
}
