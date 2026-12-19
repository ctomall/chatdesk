package com.ctomall.chatdesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskSessionAccessTest {
    private fun incoming(id: String, jid: String, name: String, ts: Long, ownJid: String = "999@s.whatsapp.net") =
        com.ctomall.chatdesk.bridge.ChatDeskIncomingMessage(id, jid, jid, name, false, ts, "你好", "TEXT", ownJid)

    @Test fun internationalPhoneNormalizationAcceptsFormattingButRejectsInvalidInput() {
        assertEquals("8613800000000", ChatDeskNewChatPolicy.normalizePhone("+86 138-0000-0000"))
        assertEquals("8613800000000", ChatDeskNewChatPolicy.normalizePhone("86 (138) 0000 0000"))
        assertEquals("8613800000000", ChatDeskNewChatPolicy.normalizePhone("8613800000000"))
        assertEquals("+8613800000000", ChatDeskNewChatPolicy.displayPhone("8613800000000"))
        // Country code is not guessed: a leading zero, letters, too few or too many digits are rejected.
        assertNull(ChatDeskNewChatPolicy.normalizePhone("013800000000"))
        assertNull(ChatDeskNewChatPolicy.normalizePhone("+86abc13800000000"))
        assertNull(ChatDeskNewChatPolicy.normalizePhone("12345"))
        assertNull(ChatDeskNewChatPolicy.normalizePhone("1234567890123456"))
        assertNull(ChatDeskNewChatPolicy.normalizePhone(""))
        assertNull(ChatDeskNewChatPolicy.normalizePhone("+86 138-0000-0000 ext 2"))
    }

    @Test fun candidatesSearchThreadsAndSyncedNamesWithoutMergingSameNamesOrShowingOwnAccount() {
        val pn1 = "8613800000101@s.whatsapp.net"
        val pn2 = "8613800000102@s.whatsapp.net"
        val lid = "70760223740100@lid"
        val group = "120363000000009@g.us"
        var cache = ChatDeskBridgeCache(ownJid = "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m1", pn1, "Alice", 3000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m2", pn2, "Alice", 2000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("m3", group, "周末群", 1000L))
        cache = ChatDeskBridgeCacheOps.applyContactNames(cache, listOf(
            com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent.ContactName(lid, "Bob"),
            com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent.ContactName("999@s.whatsapp.net", "我自己")
        ))
        // Blank query lists existing threads only, newest first, without inventing a row for synced-only names.
        val recent = ChatDeskNewChatPolicy.candidates(cache, "")
        assertEquals(listOf(pn1, pn2, group), recent.map { it.jid })
        assertTrue(recent.first { it.jid == pn1 }.hasThread)
        assertTrue(recent.first { it.jid == group }.isGroup)
        // Same display name stays two distinct selectable identifiers.
        assertEquals(listOf(pn1, pn2), ChatDeskNewChatPolicy.candidates(cache, "alice").map { it.jid })
        // Synced names without a thread are searchable; a label never proves identity.
        val bob = ChatDeskNewChatPolicy.candidates(cache, "bob").single()
        assertEquals(lid, bob.jid)
        assertEquals("WhatsApp 联系人", bob.subtitle)
        assertEquals(false, bob.hasThread)
        // Phone digits can find an existing PN thread; own account is not a destination.
        assertEquals(listOf(pn2), ChatDeskNewChatPolicy.candidates(cache, "+8613800000102").map { it.jid })
        assertTrue(ChatDeskNewChatPolicy.candidates(cache, "我自己").isEmpty())
        // A synced contact that already has a thread is listed once with its thread destination.
        val namedThreads = ChatDeskBridgeCacheOps.applyContactNames(cache, listOf(com.ctomall.chatdesk.bridge.ChatDeskBridgeEvent.ContactName(pn1, "Alice Chen")))
        assertEquals(1, ChatDeskNewChatPolicy.candidates(namedThreads, "alice chen").count { it.jid == pn1 })
        // No matches is a plain empty result, not a fabricated recipient.
        assertTrue(ChatDeskNewChatPolicy.candidates(namedThreads, "不存在的人").isEmpty())
    }
}
