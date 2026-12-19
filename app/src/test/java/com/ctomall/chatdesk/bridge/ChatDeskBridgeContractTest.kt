package com.ctomall.chatdesk.bridge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatDeskBridgeContractTest {
    private fun envelope(type: String, payload: String) = """{"schema":1,"type":"$type","payload":$payload}"""

    @Test fun chatDeskEnvelopeParsesOwnBridgeEvents() {
        val qr = ChatDeskEventEnvelope.parse("pairing.qr", envelope("pairing.qr", """{"code":"2@abc","timeoutSec":60}"""))
        assertEquals(ChatDeskBridgeEvent.Qr("2@abc", 60L), qr)
        val code = ChatDeskEventEnvelope.parse("pairing.code", envelope("pairing.code", """{"code":"ABCD1234","timeoutSec":120}"""))
        assertEquals(ChatDeskBridgeEvent.PairCode("ABCD1234", 120L), code)
        val msg = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"m1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"你好","msgType":"TEXT","ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("m1", msg.message.id)
        assertEquals("你好", msg.message.text)
        assertEquals("Alice", msg.message.senderName)
        val sent = ChatDeskEventEnvelope.parse("message.sent", envelope("message.sent", """{"id":"s1","chatJid":"123@s.whatsapp.net"}"""))
        assertEquals(ChatDeskBridgeEvent.MessageSent("s1", "123@s.whatsapp.net"), sent)
        val receipt = ChatDeskEventEnvelope.parse("message.receipt", envelope("message.receipt", """{"ids":["s1","s2"],"status":"READ","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","timestamp":1700000005000}"""))
        assertEquals(ChatDeskBridgeEvent.Receipt(listOf("s1", "s2"), "READ", "123@s.whatsapp.net", 1700000005000L), receipt)
        val reaction = ChatDeskEventEnvelope.parse("message.reaction", envelope("message.reaction", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m1","senderJid":"123@s.whatsapp.net","fromMe":false,"emoji":"❤️","timestamp":1700000006000}"""))
        assertEquals(ChatDeskBridgeEvent.Reaction("m1", "❤️", "123@s.whatsapp.net", "123@s.whatsapp.net", false, 1700000006000L), reaction)
        val edited = ChatDeskEventEnvelope.parse("message.edited", envelope("message.edited", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m1","newText":"改过的内容","fromMe":false}"""))
        assertEquals(ChatDeskBridgeEvent.Edited("m1", "改过的内容", "123@s.whatsapp.net", false), edited)
        val revoked = ChatDeskEventEnvelope.parse("message.revoked", envelope("message.revoked", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m1","fromMe":false}"""))
        assertEquals(ChatDeskBridgeEvent.Revoked("m1", "123@s.whatsapp.net", false), revoked)
        val history = ChatDeskEventEnvelope.parse(
            "chat.history",
            envelope("chat.history", """{"chatJid":"123@s.whatsapp.net","name":"Alice","archived":false,"pinned":1,"unreadCount":2,"lastTimestamp":1700000009000,"messages":[{"id":"h1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000008000,"text":"历史消息","msgType":"TEXT","ownJid":"999@s.whatsapp.net"}]}""")
        ) as ChatDeskBridgeEvent.ChatHistory
        assertEquals("Alice", history.name)
        assertEquals(1, history.pinned)
        assertEquals(2, history.unreadCount)
        assertEquals("历史消息", history.messages.single().text)
        val progress = ChatDeskEventEnvelope.parse("history.progress", envelope("history.progress", """{"syncType":"RECENT","progress":42,"conversations":3}"""))
        assertEquals(ChatDeskBridgeEvent.HistoryProgress("RECENT", 42, 3), progress)
        val media = ChatDeskEventEnvelope.parse("media.downloaded", envelope("media.downloaded", """{"chatJid":"123@s.whatsapp.net","messageId":"img-1","localPath":"/files/chatdesk_media/img-1.jpg","fileSize":4096}"""))
        assertEquals(ChatDeskBridgeEvent.MediaDownloaded("123@s.whatsapp.net", "img-1", "/files/chatdesk_media/img-1.jpg", 4096L), media)
        val names = ChatDeskEventEnvelope.parse("contacts.names", envelope("contacts.names", """{"names":[{"jid":"70760223740145@lid","name":"Ctomall"},{"jid":"123@s.whatsapp.net","name":"Alice"}]}"""))
        assertEquals(
            ChatDeskBridgeEvent.ContactNames(listOf(ChatDeskBridgeEvent.ContactName("70760223740145@lid", "Ctomall"), ChatDeskBridgeEvent.ContactName("123@s.whatsapp.net", "Alice"))),
            names
        )
        val aliases = ChatDeskEventEnvelope.parse("identity.mappings", envelope("identity.mappings", """{"mappings":[{"jid":"86123456789@s.whatsapp.net","altJid":"70760223740145@lid"}]}"""))
        assertEquals(ChatDeskBridgeEvent.IdentityMappings(listOf(ChatDeskBridgeEvent.JidAlias("86123456789@s.whatsapp.net", "70760223740145@lid"))), aliases)
        val received = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"m1","chatJid":"70760223740145@lid","chatAltJid":"86123456789@s.whatsapp.net","senderJid":"70760223740145@lid","senderName":"Ctomall","fromMe":false,"timestamp":1700000000000,"text":"hi","msgType":"TEXT","durationSec":0,"ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("86123456789@s.whatsapp.net", received.message.chatAltJid)
        val voice = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"v1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"","msgType":"AUDIO","durationSec":9,"ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals(9, voice.message.durationSeconds)
        assertEquals("AUDIO", voice.message.msgType)
        val document = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"d1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"","msgType":"DOCUMENT","durationSec":0,"fileName":"report.pdf","mimeType":"application/pdf","fileSize":204800,"ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("report.pdf", document.message.fileName)
        assertEquals("application/pdf", document.message.mimeType)
        assertEquals(204800L, document.message.fileSize)
        val location = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"l1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"","msgType":"LOCATION","locationName":"西湖","locationAddress":"杭州市西湖区","latitude":30.25,"longitude":120.15,"ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("西湖", location.message.locationName)
        assertEquals("杭州市西湖区", location.message.locationAddress)
        assertEquals(30.25, location.message.latitude, 0.0001)
        assertEquals(120.15, location.message.longitude, 0.0001)
        val contact = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"c1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"","msgType":"CONTACT","contactName":"张三","contactPhone":"+8613800000000","ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("张三", contact.message.contactName)
        assertEquals("+8613800000000", contact.message.contactPhone)
        val poll = ChatDeskEventEnvelope.parse(
            "message.received",
            envelope("message.received", """{"id":"p1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","fromMe":false,"timestamp":1700000000000,"text":"","msgType":"POLL","pollQuestion":"周末去哪？","pollOptions":["西湖","灵隐寺"],"pollSelectable":1,"ownJid":"999@s.whatsapp.net"}""")
        ) as ChatDeskBridgeEvent.MessageReceived
        assertEquals("POLL", poll.message.msgType)
        assertEquals("周末去哪？", poll.message.pollQuestion)
        assertEquals(listOf("西湖", "灵隐寺"), poll.message.pollOptions)
        assertEquals(1, poll.message.pollSelectable)
        val failure = ChatDeskEventEnvelope.parse("bridge.error", envelope("bridge.error", """{"message":"offline"}"""))
        assertEquals(ChatDeskBridgeEvent.Failure("offline"), failure)
    }

    @Test fun chatDeskEnvelopeRejectsWrongSchemaOrType() {
        val badSchema = runCatching { ChatDeskEventEnvelope.parse("bridge.state", """{"schema":2,"type":"bridge.state","payload":{"state":"idle"}}""") }
        assertTrue(badSchema.isFailure)
        val mismatch = runCatching { ChatDeskEventEnvelope.parse("pairing.qr", envelope("bridge.state", """{"state":"idle"}""")) }
        assertTrue(mismatch.isFailure)
    }

    @Test fun chatDeskReducerDrivesConnectionStateFromOwnEvents() {
        var s = ChatDeskBridgeSnapshot()
        s = ChatDeskEventEnvelope.reduce(s, "pairing.qr", envelope("pairing.qr", """{"code":"qr1","timeoutSec":60}"""))
        assertEquals("qr1", s.qrCode)
        s = ChatDeskEventEnvelope.reduce(s, "pairing.code", envelope("pairing.code", """{"code":"CODE1234","timeoutSec":120}"""))
        assertEquals("CODE1234", s.pairCode)
        s = ChatDeskEventEnvelope.reduce(s, "bridge.state", envelope("bridge.state", """{"state":"connected","ownJid":"999@s.whatsapp.net","message":"ready"}"""))
        assertTrue(s.connected)
        assertEquals("999@s.whatsapp.net", s.ownJid)
        assertNull(s.qrCode)
        assertNull(s.pairCode)
        s = ChatDeskEventEnvelope.reduce(s, "bridge.error", envelope("bridge.error", """{"message":"network timeout"}"""))
        // Ordinary operation errors are reported via Toast/message, but only bridge.state may disconnect the UI.
        assertEquals("connected", s.phase)
        assertTrue(s.connected)
        assertTrue(s.loggedIn)
        assertEquals("network timeout", s.message)
        s = ChatDeskEventEnvelope.reduce(s, "bridge.state", envelope("bridge.state", """{"state":"logged_out","message":"unlinked"}"""))
        assertEquals("logged_out", s.phase)
        assertFalse(s.loggedIn)
        s = ChatDeskEventEnvelope.reduce(s, "message.receipt", envelope("message.receipt", """{"ids":["m1"],"status":"DELIVERED","chatJid":"123@s.whatsapp.net","timestamp":1}"""))
        assertEquals("message.receipt", s.lastEventType)
        s = ChatDeskEventEnvelope.reduce(s, "bridge.state", envelope("bridge.state", """{"state":"disconnected","message":"transport disconnected"}"""))
        assertEquals("disconnected", s.phase)
        assertFalse(s.connected)
    }

    @Test fun contactResolvedCarriesExplicitTargetAndNeverMarksBridgeErrored() {
        val registered = ChatDeskEventEnvelope.parse(
            "contact.resolved",
            envelope("contact.resolved", """{"requestId":"req-1","status":"registered","phone":"8613800000100","jid":"8613800000100@s.whatsapp.net","altJid":"70760223740199@lid","isBusiness":false,"message":""}""")
        ) as ChatDeskBridgeEvent.ContactResolved
        assertEquals("req-1", registered.resolution.requestId)
        assertEquals("registered", registered.resolution.status)
        assertEquals("8613800000100", registered.resolution.phone)
        assertEquals("8613800000100@s.whatsapp.net", registered.resolution.jid)
        assertEquals("70760223740199@lid", registered.resolution.altJid)
        assertFalse(registered.resolution.isBusiness)
        val notFound = ChatDeskEventEnvelope.parse(
            "contact.resolved",
            envelope("contact.resolved", """{"requestId":"req-2","status":"not_registered","phone":"8613800000101","jid":"","altJid":"","message":"未找到该号码的 WhatsApp 账号"}""")
        ) as ChatDeskBridgeEvent.ContactResolved
        assertEquals("not_registered", notFound.resolution.status)
        assertEquals("", notFound.resolution.jid)
        val connected = ChatDeskEventEnvelope.reduce(ChatDeskBridgeSnapshot(phase = "connected", connected = true, loggedIn = true), registered)
        assertEquals("contact.resolved", connected.lastEventType)
        assertTrue(connected.connected)
        assertEquals("connected", connected.phase)
    }

    @Test fun mediaFailedIsStructuredAndDoesNotMarkBridgeDisconnected() {
        val failed = ChatDeskEventEnvelope.parse(
            "media.failed",
            envelope("media.failed", """{"chatJid":"123@s.whatsapp.net","messageId":"img-1","kind":"IMAGE","reason":"unavailable","message":"当前没有下载资料，可请对方重发"}""")
        ) as ChatDeskBridgeEvent.MediaFailed
        assertEquals("123@s.whatsapp.net", failed.chatJid)
        assertEquals("img-1", failed.messageId)
        assertEquals("IMAGE", failed.kind)
        assertEquals("unavailable", failed.reason)
        assertEquals("当前没有下载资料，可请对方重发", failed.message)
        val connected = ChatDeskEventEnvelope.reduce(ChatDeskBridgeSnapshot(phase = "connected", connected = true, loggedIn = true), failed)
        assertEquals("media.failed", connected.lastEventType)
        assertTrue(connected.connected)
        assertEquals("connected", connected.phase)
        val retryable = ChatDeskEventEnvelope.parse(
            "media.failed",
            envelope("media.failed", """{"chatJid":"123@s.whatsapp.net","messageId":"a-1","kind":"AUDIO","reason":"error","message":"语音下载失败，请稍后重试"}""")
        ) as ChatDeskBridgeEvent.MediaFailed
        assertEquals("error", retryable.reason)
    }

    @Test fun chatActionResultCarriesRequestOutcomeAndNeverFakesBridgeError() {
        val ok = ChatDeskEventEnvelope.parse(
            "chat.action_result",
            envelope("chat.action_result", """{"requestId":"action-1","chatJid":"123@s.whatsapp.net","action":"pin","ok":true,"message":""}""")
        ) as ChatDeskBridgeEvent.ChatActionResult
        assertEquals("action-1", ok.requestId)
        assertEquals("123@s.whatsapp.net", ok.chatJid)
        assertEquals("pin", ok.action)
        assertTrue(ok.ok)
        val failed = ChatDeskEventEnvelope.parse(
            "chat.action_result",
            envelope("chat.action_result", """{"requestId":"action-2","chatJid":"123@s.whatsapp.net","action":"archive","ok":false,"message":"WhatsApp 未确认此操作"}""")
        ) as ChatDeskBridgeEvent.ChatActionResult
        assertFalse(failed.ok)
        assertEquals("WhatsApp 未确认此操作", failed.message)
        val connected = ChatDeskEventEnvelope.reduce(ChatDeskBridgeSnapshot(phase = "connected", connected = true, loggedIn = true), failed)
        assertEquals("chat.action_result", connected.lastEventType)
        assertTrue(connected.connected)
        assertEquals("connected", connected.phase)
    }

    @Test fun blockResultAndBlockStateParseAndNeverMarkBridgeDisconnected() {
        val connected = ChatDeskBridgeSnapshot(phase = "connected", connected = true, loggedIn = true)
        val blocked = ChatDeskEventEnvelope.parse(
            "contact.block_result",
            envelope("contact.block_result", """{"requestId":"block-1","chatJid":"123@s.whatsapp.net","action":"block","ok":true,"message":""}""")
        ) as ChatDeskBridgeEvent.BlockResult
        assertEquals("block-1", blocked.requestId)
        assertEquals("123@s.whatsapp.net", blocked.chatJid)
        assertEquals("block", blocked.action)
        assertTrue(blocked.ok)
        val failed = ChatDeskEventEnvelope.parse(
            "contact.block_result",
            envelope("contact.block_result", """{"requestId":"block-2","chatJid":"123@s.whatsapp.net","action":"unblock","ok":false,"message":"WhatsApp 未确认此操作"}""")
        ) as ChatDeskBridgeEvent.BlockResult
        assertEquals("unblock", failed.action)
        assertFalse(failed.ok)
        val state = ChatDeskEventEnvelope.parse(
            "contact.block_state",
            envelope("contact.block_state", """{"requestId":"query-1","chatJid":"70760223740145@lid","blocked":true,"ok":true,"message":""}""")
        ) as ChatDeskBridgeEvent.BlockState
        assertEquals("query-1", state.requestId)
        assertEquals("70760223740145@lid", state.chatJid)
        assertTrue(state.blocked)
        assertTrue(state.ok)
        val stateFailed = ChatDeskEventEnvelope.parse(
            "contact.block_state",
            envelope("contact.block_state", """{"requestId":"query-2","chatJid":"123@s.whatsapp.net","blocked":false,"ok":false,"message":"无法确认拉黑状态"}""")
        ) as ChatDeskBridgeEvent.BlockState
        assertFalse(stateFailed.ok)
        assertFalse(stateFailed.blocked)
        for (event in listOf(blocked, failed, state, stateFailed)) {
            val next = ChatDeskEventEnvelope.reduce(connected, event)
            assertTrue(next.connected)
            assertEquals("connected", next.phase)
            assertTrue(next.lastEventType == "contact.block_result" || next.lastEventType == "contact.block_state")
        }
    }

    @Test fun profileResultsParseSyncPendingAndNeverMarkBridgeDisconnected() {
        val connected = ChatDeskBridgeSnapshot(phase = "connected", connected = true, loggedIn = true)
        val synced = ChatDeskEventEnvelope.parse(
            "profile.push_name_result",
            envelope("profile.push_name_result", """{"requestId":"pn-1","name":"小林","ok":true,"syncPending":false,"message":"WhatsApp 推送名称已更新并同步"}""")
        ) as ChatDeskBridgeEvent.PushNameResult
        assertEquals("pn-1", synced.requestId)
        assertEquals("小林", synced.name)
        assertTrue(synced.ok)
        assertFalse(synced.syncPending)
        val pending = ChatDeskEventEnvelope.parse(
            "profile.push_name_result",
            envelope("profile.push_name_result", """{"requestId":"pn-2","name":"小林","ok":true,"syncPending":true,"message":"推送名称已生效，但同步到其他设备尚未完成"}""")
        ) as ChatDeskBridgeEvent.PushNameResult
        assertTrue(pending.ok)
        assertTrue(pending.syncPending)
        val failed = ChatDeskEventEnvelope.parse(
            "profile.push_name_result",
            envelope("profile.push_name_result", """{"requestId":"pn-3","name":"小林","ok":false,"syncPending":false,"message":"WhatsApp 未确认资料更新"}""")
        ) as ChatDeskBridgeEvent.PushNameResult
        assertFalse(failed.ok)
        val about = ChatDeskEventEnvelope.parse(
            "profile.about_result",
            envelope("profile.about_result", """{"requestId":"ab-1","ok":true,"cleared":false,"message":"WhatsApp 个性签名已更新"}""")
        ) as ChatDeskBridgeEvent.AboutResult
        assertEquals("ab-1", about.requestId)
        assertTrue(about.ok)
        assertFalse(about.cleared)
        val cleared = ChatDeskEventEnvelope.parse(
            "profile.about_result",
            envelope("profile.about_result", """{"requestId":"ab-2","ok":true,"cleared":true,"message":"已清除 WhatsApp 个性签名"}""")
        ) as ChatDeskBridgeEvent.AboutResult
        assertTrue(cleared.cleared)
        val aboutFailed = ChatDeskEventEnvelope.parse(
            "profile.about_result",
            envelope("profile.about_result", """{"requestId":"ab-3","ok":false,"cleared":false,"message":"尚未连接 WhatsApp，资料未更新"}""")
        ) as ChatDeskBridgeEvent.AboutResult
        assertFalse(aboutFailed.ok)
        for (event in listOf<ChatDeskBridgeEvent>(synced, pending, failed, about, cleared, aboutFailed)) {
            val next = ChatDeskEventEnvelope.reduce(connected, event)
            assertTrue(next.connected)
            assertEquals("connected", next.phase)
            assertTrue(next.lastEventType == "profile.push_name_result" || next.lastEventType == "profile.about_result")
        }
    }
}
