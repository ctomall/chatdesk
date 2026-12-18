package com.ctomall.chatdesk

import com.ctomall.chatdesk.bridge.ChatDeskIncomingMessage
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
}
