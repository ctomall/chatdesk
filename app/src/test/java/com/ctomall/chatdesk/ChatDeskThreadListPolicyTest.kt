package com.ctomall.chatdesk

import com.ctomall.chatdesk.bridge.ChatDeskIncomingMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskThreadListPolicyTest {
    private fun incoming(id: String, jid: String, text: String, ts: Long) =
        ChatDeskIncomingMessage(id, jid, jid, "联系人", false, ts, text, "TEXT", "999@s.whatsapp.net")

    @Test fun draftPreviewIsSingleLinePrefixedLimitedAndNullWhenEmpty() {
        assertNull(ChatDeskThreadListPolicy.draftPreview(null))
        assertNull(ChatDeskThreadListPolicy.draftPreview("   \n  "))
        assertEquals("草稿：明天见", ChatDeskThreadListPolicy.draftPreview("  明天见  "))
        assertEquals("草稿：第一行 第二行", ChatDeskThreadListPolicy.draftPreview("第一行\n\n第二行"))
        val long = ChatDeskThreadListPolicy.draftPreview("字".repeat(120))!!
        assertEquals("草稿：" + "字".repeat(80), long)
    }

    @Test fun archivedViewShowsOnlyRealArchivedThreadsAndCountsThemSeparately() {
        val active = "111@s.whatsapp.net"
        val archived = "222@s.whatsapp.net"
        val legacy = "333@s.whatsapp.net"
        var cache = ChatDeskBridgeCache(ownJid = "999@s.whatsapp.net")
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("a1", active, "正常会话", 3000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("b1", archived, "旧归档", 2000L))
        cache = ChatDeskBridgeCacheOps.ingest(cache, incoming("c1", legacy, "旧不支持消息", 1000L))
        cache = cache.copy(threads = cache.threads.map {
            when (it.jid) {
                archived -> it.copy(archived = true)
                legacy -> it.copy(archived = true, lastText = ChatDeskThreadListPolicy.LEGACY_UNSUPPORTED)
                else -> it
            }
        })
        val nameOf = { jid: String -> "名字" + jid.take(3) }
        assertEquals(listOf(active), ChatDeskThreadListPolicy.visibleThreads(cache, "", nameOf, archivedOnly = false).map { it.jid })
        assertEquals(listOf(archived), ChatDeskThreadListPolicy.visibleThreads(cache, "", nameOf, archivedOnly = true).map { it.jid })
        assertEquals(1, ChatDeskThreadListPolicy.archivedCount(cache))
        // Archived threads are searchable by name only in the archived view; active view never leaks them.
        assertTrue(ChatDeskThreadListPolicy.visibleThreads(cache, "名字222", nameOf, archivedOnly = false).isEmpty())
        assertEquals(listOf(archived), ChatDeskThreadListPolicy.visibleThreads(cache, "名字222", nameOf, archivedOnly = true).map { it.jid })
        // Legacy unsupported rows stay hidden and are not counted as archived.
        assertTrue(ChatDeskThreadListPolicy.visibleThreads(cache, "名字333", nameOf, archivedOnly = true).isEmpty())
    }

    @Test fun draftOverridesOnlyPreviewAndSearchTextWithoutChangingMessageTimeOrStoredLastMessage() {
        val jid = "123@s.whatsapp.net"
        var cache = ChatDeskBridgeCacheOps.ingest(ChatDeskBridgeCache(), incoming("m1", jid, "上一条真实消息", 5000L))
        val before = cache.threads.single()
        cache = ChatDeskBridgeCacheOps.setDraft(cache, jid, "明天见")
        val after = cache.threads.single()
        assertEquals("明天见", cache.drafts[jid])
        assertEquals(before.lastText, after.lastText)
        assertEquals(5000L, after.lastTimestamp)
        // Draft text is searchable in the active list even though it is not a sent message.
        val nameOf = { _: String -> "Alice" }
        assertEquals(listOf(jid), ChatDeskThreadListPolicy.visibleThreads(cache, "草稿", nameOf, archivedOnly = false).map { it.jid })
        assertEquals(listOf(jid), ChatDeskThreadListPolicy.visibleThreads(cache, "明天见", nameOf, archivedOnly = false).map { it.jid })
        // Clearing the draft restores the previous message preview without touching time or messages.
        val cleared = ChatDeskBridgeCacheOps.setDraft(cache, jid, "")
        assertTrue(cleared.drafts.isEmpty())
        assertEquals("上一条真实消息", cleared.threads.single().lastText)
        assertEquals(5000L, cleared.threads.single().lastTimestamp)
        assertNull(ChatDeskThreadListPolicy.draftPreview(cleared.drafts[jid]))
    }
}
