package com.ctomall.chatdesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatDeskActionPolicyTest {
    @Test fun optionsOfferForwardActionsByDefaultAndToggleToReverseActionsFromThreadState() {
        val fresh = ChatDeskActionPolicy.options(null)
        assertEquals(listOf("archive", "pin", "mute"), fresh.map { it.action })
        assertEquals(listOf("归档会话", "置顶会话", "静音会话"), fresh.map { it.label })
        val active = ChatDeskActionPolicy.options(ChatDeskThread(jid = "123@s.whatsapp.net"))
        assertEquals(listOf("archive", "pin", "mute"), active.map { it.action })
        val archivedPinnedMuted = ChatDeskThread(jid = "123@s.whatsapp.net", archived = true, pinned = 1700000000, muted = true)
        val reverse = ChatDeskActionPolicy.options(archivedPinnedMuted)
        assertEquals(listOf("unarchive", "unpin", "unmute"), reverse.map { it.action })
        assertEquals(listOf("取消归档", "取消置顶", "取消静音"), reverse.map { it.label })
        for (option in fresh + reverse) assertTrue(option.action in ChatDeskActionPolicy.ACTIONS)
    }

    @Test fun successMessagesMatchOnlyTheConfirmedAction() {
        assertEquals("已归档", ChatDeskActionPolicy.successMessage("archive"))
        assertEquals("已取消归档", ChatDeskActionPolicy.successMessage("unarchive"))
        assertEquals("已置顶", ChatDeskActionPolicy.successMessage("pin"))
        assertEquals("已取消置顶", ChatDeskActionPolicy.successMessage("unpin"))
        assertEquals("已静音", ChatDeskActionPolicy.successMessage("mute"))
        assertEquals("已取消静音", ChatDeskActionPolicy.successMessage("unmute"))
        assertEquals("会话状态已更新", ChatDeskActionPolicy.successMessage("unknown"))
    }

    @Test fun blockOptionTogglesByBlockedStateAndNeverUsesUnblockForFreshThread() {
        val fresh = ChatDeskActionPolicy.blockOption(ChatDeskThread(jid = "123@s.whatsapp.net"))
        assertTrue(fresh.block)
        assertEquals("拉黑此会话", fresh.label)
        assertEquals("block", fresh.icon)
        assertEquals("已拉黑该 WhatsApp 会话", fresh.successMessage)
        val blocked = ChatDeskActionPolicy.blockOption(ChatDeskThread(jid = "70760223740145@lid", blocked = true))
        assertTrue(!blocked.block)
        assertEquals("解除拉黑", blocked.label)
        assertEquals("已解除拉黑", blocked.successMessage)
        // Success message is only for UI confirmation after the matching ok=true result arrives.
        assertEquals("拉黑此会话", ChatDeskActionPolicy.blockOption(null).label)
    }
}
