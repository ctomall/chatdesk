package com.ctomall.chatdesk

import android.content.Context
import java.io.File
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.ctomall.chatdesk.bridge.BridgeEventListener
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ChatBridgeIntegrationTest {
    private class Port : ChatBridgePort {
        override val loaded = true
        lateinit var listener: BridgeEventListener
        val sends = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String>>()
        val contents = java.util.concurrent.CopyOnWriteArrayList<Pair<String, OutboundContent>>()
        @Volatile var fail = false
        val downloads = java.util.concurrent.CopyOnWriteArrayList<String>()
        val actions = java.util.concurrent.CopyOnWriteArrayList<Triple<String, String, String>>()
        val reports = java.util.concurrent.CopyOnWriteArrayList<String>()
        val savedContacts = java.util.concurrent.CopyOnWriteArrayList<String>()
        val votes = java.util.concurrent.CopyOnWriteArrayList<String>()
        val groupInfos = java.util.concurrent.CopyOnWriteArrayList<String>()
        val groupLists = java.util.concurrent.CopyOnWriteArrayList<String>()
        val groupActions = java.util.concurrent.CopyOnWriteArrayList<String>()
        val createdGroups = java.util.concurrent.CopyOnWriteArrayList<String>()
        val peerInfoRequests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val presenceSubscriptions = java.util.concurrent.CopyOnWriteArrayList<String>()
        val chatStatesSent = java.util.concurrent.CopyOnWriteArrayList<String>()
        val labelsViews = java.util.concurrent.CopyOnWriteArrayList<String>()
        val labelActions = java.util.concurrent.CopyOnWriteArrayList<String>()
        val starRequests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val quotedSends = java.util.concurrent.CopyOnWriteArrayList<String>()
        val privacyFetches = java.util.concurrent.CopyOnWriteArrayList<String>()
        val privacySets = java.util.concurrent.CopyOnWriteArrayList<String>()
        val ephemeralSets = java.util.concurrent.CopyOnWriteArrayList<String>()
        val defaultEphemeralSets = java.util.concurrent.CopyOnWriteArrayList<String>()
        val linkPreviewSets = java.util.concurrent.CopyOnWriteArrayList<String>()
        val avatarRequests = java.util.concurrent.CopyOnWriteArrayList<String>()
        val statusViews = java.util.concurrent.CopyOnWriteArrayList<String>()
        val statusReactionsSent = java.util.concurrent.CopyOnWriteArrayList<String>()
        val statusTextPosts = java.util.concurrent.CopyOnWriteArrayList<String>()
        override fun chatAction(requestId: String, chatJid: String, action: String): Boolean { actions += Triple(requestId, chatJid, action); return true }
        override fun blockContact(requestId: String, chatJid: String, block: Boolean): Boolean { actions += Triple(requestId, chatJid, if (block) "block" else "unblock"); return true }
        override fun reportSpam(requestId: String, chatJid: String, messageId: String, senderJid: String, timestampMillis: Long, flow: String): Boolean {
            reports += listOf(requestId, chatJid, messageId, senderJid, timestampMillis.toString(), flow).joinToString("|")
            return true
        }
        override fun saveContact(requestId: String, jid: String, fullName: String, firstName: String): Boolean {
            savedContacts += listOf(requestId, jid, fullName, firstName).joinToString("|")
            return true
        }
        override fun votePoll(requestId: String, chatJid: String, messageId: String, optionsText: String): Boolean {
            votes += listOf(requestId, chatJid, messageId, optionsText).joinToString("|")
            return true
        }
        override fun groupInfo(requestId: String, groupJid: String): Boolean { groupInfos += "$requestId|$groupJid"; return true }
        override fun groupList(requestId: String): Boolean { groupLists += requestId; return true }
        override fun createGroup(requestId: String, subject: String, participantsText: String): Boolean {
            createdGroups += listOf(requestId, subject, participantsText).joinToString("|")
            return true
        }
        override fun groupAction(requestId: String, groupJid: String, action: String, payload: String): Boolean {
            groupActions += listOf(requestId, groupJid, action, payload).joinToString("|")
            return true
        }
        override fun fetchPeerInfo(requestId: String, jid: String): Boolean { peerInfoRequests += "$requestId|$jid"; return true }
        override fun subscribePresence(jid: String): Boolean { presenceSubscriptions += jid; return true }
        override fun sendChatState(chatJid: String, state: String): Boolean { chatStatesSent += "$chatJid|$state"; return true }
        override fun labelsView(requestId: String): Boolean { labelsViews += requestId; return true }
        override fun labelAction(requestId: String, action: String, labelId: String, chatJid: String, name: String): Boolean {
            labelActions += listOf(requestId, action, labelId, chatJid, name).joinToString("|")
            return true
        }
        override fun starMessage(requestId: String, chatJid: String, messageId: String, fromMe: Boolean, senderJid: String, star: Boolean): Boolean {
            starRequests += listOf(requestId, chatJid, messageId, fromMe.toString(), senderJid, star.toString()).joinToString("|")
            return true
        }
        override fun sendTextQuoted(chatJid: String, text: String, quotedId: String): String? {
            quotedSends += "$chatJid|$quotedId|$text"
            return "quoted-server-1"
        }
        override fun fetchPrivacy(requestId: String): Boolean { privacyFetches += requestId; return true }
        override fun setPrivacy(requestId: String, category: String, value: String): Boolean {
            privacySets += listOf(requestId, category, value).joinToString("|")
            return true
        }
        override fun setEphemeral(requestId: String, chatJid: String, seconds: Int): Boolean {
            ephemeralSets += "$requestId|$chatJid|$seconds"
            return true
        }
        override fun setDefaultEphemeral(requestId: String, seconds: Int): Boolean {
            defaultEphemeralSets += "$requestId|$seconds"
            return true
        }
        override fun setLinkPreviews(requestId: String, disabled: Boolean): Boolean {
            linkPreviewSets += "$requestId|$disabled"
            return true
        }
        override fun fetchAvatar(requestId: String, jid: String): Boolean {
            avatarRequests += "$requestId|$jid"
            return true
        }
        override fun markStatusViewed(requestId: String, messageId: String, senderJid: String): Boolean {
            statusViews += "$requestId|$messageId|$senderJid"
            return true
        }
        override fun sendStatusReaction(senderJid: String, messageId: String, emoji: String): Boolean {
            statusReactionsSent += "$senderJid|$messageId|$emoji"
            return true
        }
        override fun sendStatusText(requestId: String, text: String, background: Long, recipientsText: String): Boolean {
            statusTextPosts += "$requestId|$text|$background|$recipientsText"
            return true
        }
        override fun mediaAvailable(chatJid: String, id: String) = true
        override fun download(chatJid: String, id: String, kind: String, destination: String): Boolean {
            downloads += "$chatJid|$id|$kind"
            if (fail) return false
            File(destination).writeText("test downloaded bytes")
            return true
        }
        @Volatile var throwOnSend = false
        @Volatile var sendEntered: CountDownLatch? = null
        @Volatile var releaseSend: CountDownLatch? = null
        @Volatile var sendReturned: CountDownLatch? = null
        override fun init(directory: String, listener: BridgeEventListener): Boolean { this.listener = listener; return true }
        override fun connect() {}
        override fun sendText(chatJid: String, text: String): String? { sends += chatJid to text; return "server-test-1" }
        override fun send(chatJid: String, content: OutboundContent): String? {
            contents += chatJid to content
            sendEntered?.countDown()
            check(releaseSend?.await(5, TimeUnit.SECONDS) != false) { "Test did not release send" }
            if (throwOnSend) error("Port failure")
            sendReturned?.countDown()
            return if (fail) null else "media-${contents.size}"
        }
        fun emit(type: String, payload: String) = listener.onEvent(type, JSONObject().put("schema", 1).put("type", type).put("payload", JSONObject(payload)).toString())
    }
    private fun await(predicate: () -> Boolean) {
        val deadline = System.nanoTime() + 5_000_000_000L
        while (!predicate() && System.nanoTime() < deadline) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("Timed out waiting for bridge result", predicate())
    }
    @Test fun originalMenuActionsDoNotChangeProjectionUntilMatchingSuccessResult() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"action-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "action-target@s.whatsapp.net"
        port.emit("message.received", """{"id":"action-row","chatJid":"$jid","senderJid":"$jid","fromMe":false,"timestamp":1,"text":"用于操作测试","msgType":"TEXT","ownJid":"action-owner@s.whatsapp.net"}""")
        await { manager.cache.threads.any { it.jid == jid } }
        manager.performChatAction(jid, "archive")
        await { port.actions.size == 1 }
        assertFalse(manager.cache.threads.single().archived)
        val request = port.actions[0].first
        port.emit("chat.action_result", """{"requestId":"wrong-id","chatJid":"$jid","action":"archive","ok":true}""")
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(manager.cache.threads.single().archived)
        port.emit("chat.action_result", """{"requestId":"$request","chatJid":"$jid","action":"archive","ok":true}""")
        await { manager.cache.threads.single().archived }
        manager.performBlockAction(jid, true)
        await { port.actions.size == 2 }
        assertFalse(manager.cache.threads.single().blocked)
        port.emit("contact.block_result", """{"requestId":"${port.actions[1].first}","chatJid":"$jid","action":"block","ok":false,"message":"服务端拒绝"}""")
        await { manager.pendingBlockRequests.isEmpty() }
        assertFalse(manager.cache.threads.single().blocked)
    }
    @Test fun mediaDownloadFailureCanRetryAndSuccessfulFileUpdatesSameIncomingLine() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"download-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        port.emit("message.received", """{"id":"download-image-1","chatJid":"download-target@s.whatsapp.net","senderJid":"download-target@s.whatsapp.net","senderName":"测试","fromMe":false,"timestamp":1000,"text":"[图片]","msgType":"IMAGE","ownJid":"download-owner@s.whatsapp.net"}""")
        await { manager.cache.messages["download-target@s.whatsapp.net"].orEmpty().size == 1 }
        val jid = "download-target@s.whatsapp.net"
        val line = manager.cache.messages[jid]!!.single()
        port.fail = true
        manager.downloadMedia(jid, line)
        await { manager.mediaTasks[ChatDeskMediaPolicy.key(jid, line.id)]?.state == "FAILED" }
        port.fail = false
        manager.downloadMedia(jid, line)
        await { manager.cache.messages[jid]!!.single().mediaPath.isNotBlank() }
        val downloaded = manager.cache.messages[jid]!!.single()
        assertEquals(line.id, downloaded.id)
        assertEquals(2, port.downloads.size)
        assertTrue(File(downloaded.mediaPath).isFile)
        assertNull(manager.mediaTasks[ChatDeskMediaPolicy.key(jid, line.id)])
        File(downloaded.mediaPath).delete()
    }

    @Test fun managerLocksChatReportsIncomingMessageAndSavesWhatsAppContactThroughBridgePort() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"extras-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "extras-target@s.whatsapp.net"
        port.emit("message.received", """{"id":"report-row","chatJid":"$jid","senderJid":"$jid","senderName":"测试联系人","fromMe":false,"timestamp":1690000123000,"text":"需要举报的入站消息","msgType":"TEXT","ownJid":"extras-owner@s.whatsapp.net"}""")
        await { manager.cache.messages[jid].orEmpty().any { it.id == "report-row" } }

        manager.performChatAction(jid, "lock")
        await { port.actions.size == 1 }
        assertEquals("lock", port.actions.single().third)
        assertFalse("Local lock must wait for WhatsApp's success result", manager.cache.threads.single().locked)
        port.emit("chat.action_result", """{"requestId":"${port.actions.single().first}","chatJid":"$jid","action":"lock","ok":true}""")
        await { manager.cache.threads.single().locked }
        port.emit("chat.lock_updated", """{"chatJid":"$jid","locked":false,"timestamp":1}""")
        await { !manager.cache.threads.single().locked }

        manager.reportSpam(jid, "ContactInfo")
        await { port.reports.size == 1 }
        assertTrue(port.reports.single().contains("report-row|$jid|1690000123000|ContactInfo"))
        val reportRequest = port.reports.single().substringBefore('|')
        port.emit("report.result", """{"requestId":"$reportRequest","chatJid":"$jid","ok":true,"reportId":"r1","message":"已向 WhatsApp 提交举报"}""")
        shadowOf(Looper.getMainLooper()).idle()

        manager.saveContact(jid)
        await { port.savedContacts.size == 1 }
        val saved = port.savedContacts.single().split("|")
        assertEquals(jid, saved[1])
        assertTrue(saved[2].isNotBlank() && saved[3].isNotBlank())
        port.emit("contact.action_result", """{"requestId":"${saved[0]}","jid":"$jid","action":"save","ok":true,"message":"已保存到 WhatsApp 联系人"}""")
        shadowOf(Looper.getMainLooper()).idle()

        val lid = "123456789012345@lid"
        manager.saveContact(lid)
        assertEquals("LID-only chats must not be sent to save_contact", 1, port.savedContacts.size)
    }

    @Test fun pollVoteUsesStoredPollIdThenAppliesServerTalliesAndOwnSelection() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"poll-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "poll-target@s.whatsapp.net"
        port.emit("message.received", """{"id":"poll-1","chatJid":"$jid","senderJid":"$jid","senderName":"投票联系人","fromMe":false,"timestamp":1000,"text":"","msgType":"POLL","pollQuestion":"选哪项？","pollOptions":["A","B"],"pollSelectable":1,"ownJid":"poll-owner@s.whatsapp.net"}""")
        await { manager.cache.messages[jid].orEmpty().any { it.id == "poll-1" } }
        assertTrue(manager.cache.messages[jid]!!.single().pollVoteCounts.isEmpty())

        manager.votePoll(jid, "poll-1", listOf("A"))
        await { port.votes.size == 1 }
        val parts = port.votes.single().split("|", limit = 4)
        assertEquals(jid, parts[1])
        assertEquals("poll-1", parts[2])
        assertEquals("A", parts[3])
        assertTrue("$jid|poll-1" in manager.pendingPollVotes)
        // Repeated taps are ignored while this poll vote is pending.
        manager.votePoll(jid, "poll-1", listOf("B"))
        assertEquals(1, port.votes.size)

        port.emit("poll.vote_result", """{"requestId":"${parts[0]}","chatJid":"$jid","messageId":"poll-1","ok":true,"myVotes":["A"],"message":"已提交投票"}""")
        await { manager.pendingPollVotes.isEmpty() }
        assertEquals(listOf("A"), manager.cache.messages[jid]!!.single().pollMyVotes)

        port.emit("poll.updated", """{"chatJid":"$jid","messageId":"poll-1","options":[{"name":"A","votes":2},{"name":"B","votes":1}],"myVotes":["A"]}""")
        await { manager.cache.messages[jid]!!.single().pollVoteCounts == listOf(2, 1) }
        assertEquals(listOf("A"), manager.cache.messages[jid]!!.single().pollMyVotes)

        // A failure result must not clear the already-confirmed selection.
        manager.votePoll(jid, "poll-1", listOf("B"))
        await { port.votes.size == 2 }
        val failed = port.votes.last().substringBefore('|')
        port.emit("poll.vote_result", """{"requestId":"$failed","chatJid":"$jid","messageId":"poll-1","ok":false,"myVotes":[],"message":"服务器拒绝"}""")
        await { manager.pendingPollVotes.isEmpty() }
        assertEquals(listOf("A"), manager.cache.messages[jid]!!.single().pollMyVotes)
        assertEquals(listOf(2, 1), manager.cache.messages[jid]!!.single().pollVoteCounts)
    }

    @Test fun groupInfoListCreateAndMemberActionUseBridgeAndWaitForResults() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"group-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val groupJid = "group-1@g.us"
        manager.refreshGroupInfo(groupJid)
        await { port.groupInfos.size == 1 }
        assertTrue(manager.groupInfo.isEmpty())
        port.emit("group.info_result", """{"requestId":"x","groupJid":"$groupJid","ok":true,"subject":"测试群","description":"群描述","participantCount":2,"locked":false,"announcement":true,"participants":[{"jid":"member-1@s.whatsapp.net","phone":"member-1@s.whatsapp.net","name":"成员甲","role":"admin"},{"jid":"member-2@s.whatsapp.net","name":"成员乙","role":"member"}]}""")
        await { manager.groupInfo[groupJid] != null }
        val info = manager.groupInfo[groupJid]!!
        assertEquals("测试群", info.subject)
        assertEquals(listOf("admin", "member"), info.participants.map { it.role })
        assertTrue(info.announcement)

        manager.refreshGroupList()
        await { port.groupLists.size == 1 }
        port.emit("group.list_result", """{"requestId":"y","ok":true,"groups":[{"groupJid":"$groupJid","subject":"测试群","participantCount":3}]}""")
        await { manager.groupList.size == 1 }
        assertEquals(3, manager.groupList.single().participantCount)

        manager.performGroupAction(groupJid, "remove", "member-2@s.whatsapp.net")
        await { port.groupActions.size == 1 }
        assertEquals("remove", port.groupActions.single().split("|")[2])
        assertTrue("$groupJid|remove" in manager.pendingGroupActions)
        val actionId = port.groupActions.single().substringBefore('|')
        port.emit("group.action_result", """{"requestId":"$actionId","groupJid":"$groupJid","action":"remove","ok":true,"message":"已移除成员"}""")
        await { "$groupJid|remove" !in manager.pendingGroupActions }
        await { port.groupInfos.size >= 2 } // success refreshes the group metadata

        manager.createGroup("新群", "member-1@s.whatsapp.net")
        await { port.createdGroups.size == 1 }
        assertTrue("create" in manager.pendingGroupActions)
        val createId = port.createdGroups.single().substringBefore('|')
        port.emit("group.action_result", """{"requestId":"$createId","groupJid":"new-group@g.us","action":"create","ok":true,"message":"已创建 WhatsApp 群组"}""")
        await { "create" !in manager.pendingGroupActions }
        await { port.groupInfos.size >= 3 } // successful create also asks for the new group's metadata

        port.emit("group.changed", """{"groupJid":"$groupJid"}""")
        await { port.groupInfos.size >= 4 }
    }

    @Test fun peerInfoPresenceAboutAndChatStateFlowThroughBridgeEvents() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"peer-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "peer-target@s.whatsapp.net"
        manager.fetchPeerInfo(jid)
        await { port.peerInfoRequests.size == 1 }
        assertEquals(jid, port.peerInfoRequests.single().substringAfter('|'))
        port.emit("contact.info_result", """{"requestId":"x","jid":"$jid","ok":true,"about":"工作时间为 9-5","isBusiness":true,"verifiedName":"测试企业","username":"test","pictureId":"pic-1"}""")
        await { manager.peerInfo[jid] != null }
        assertEquals("工作时间为 9-5", manager.peerInfo[jid]!!.about)
        assertEquals("测试企业", manager.peerInfo[jid]!!.verifiedName)
        assertTrue(manager.peerInfo[jid]!!.isBusiness)

        port.emit("contact.about_updated", """{"jid":"$jid","about":"新签名"}""")
        await { manager.peerInfo[jid]!!.about == "新签名" }
        port.emit("contact.picture_changed", """{"jid":"$jid","removed":false,"pictureId":"pic-2"}""")
        await { manager.peerInfo[jid]!!.pictureId == "pic-2" }

        manager.subscribePresence(jid)
        await { port.presenceSubscriptions.size == 1 }
        assertTrue(manager.peerPresence.isEmpty())
        port.emit("contact.presence", """{"jid":"$jid","status":"available","lastSeen":12345}""")
        await { manager.peerPresence[jid]?.status == "available" }
        assertEquals(12345L, manager.peerPresence[jid]!!.lastSeen)

        manager.sendChatState(jid, "composing")
        await { port.chatStatesSent.size == 1 }
        assertEquals("$jid|composing", port.chatStatesSent.single())
        port.emit("chat.presence", """{"chatJid":"$jid","senderJid":"$jid","state":"composing"}""")
        await { manager.chatPresence["$jid|$jid"]?.state == "composing" }
    }

    @Test fun labelsNotesAndLocalMediaVisibilityAreRealLocalOrBridgeBackedState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"label-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "label-target@s.whatsapp.net"

        manager.refreshLabels()
        await { port.labelsViews.size == 1 }
        assertTrue(manager.labels.isEmpty())
        port.emit("labels.result", """{"requestId":"x","ok":true,"synced":true,"labels":[{"id":"l1","name":"客户","color":1},{"id":"l2","name":"VIP","color":2}],"memberships":[{"labelId":"l1","chatJid":"$jid"}]}""")
        await { manager.labels.size == 2 }
        assertTrue("l1|$jid" in manager.labelMemberships)
        assertTrue("l2|$jid" !in manager.labelMemberships)

        manager.labelAction("add", "l2", jid)
        await { port.labelActions.size == 1 }
        val labelParts = port.labelActions.single().split("|")
        assertEquals("add", labelParts[1])
        assertEquals("l2", labelParts[2])
        assertEquals(jid, labelParts[3])
        val actionId = port.labelActions.single().substringBefore('|')
        port.emit("label.action_result", """{"requestId":"$actionId","action":"add","labelId":"l2","chatJid":"$jid","ok":true,"message":"已添加到列表"}""")
        await { port.labelsViews.size >= 2 }
        port.emit("labels.result", """{"requestId":"y","ok":true,"labels":[{"id":"l1","name":"客户"},{"id":"l2","name":"VIP"}],"memberships":[{"labelId":"l1","chatJid":"$jid"},{"labelId":"l2","chatJid":"$jid"}]}""")
        await { "l2|$jid" in manager.labelMemberships }
        port.emit("labels.changed", """{"kind":"association"}""")
        await { port.labelsViews.size >= 3 }
        manager.labelAction("create", "", "", "展会客户")
        await { port.labelActions.any { it.split("|").getOrNull(1) == "create" } }
        val createParts = port.labelActions.first { it.split("|").getOrNull(1) == "create" }.split("|")
        assertEquals("", createParts[2])
        assertEquals("", createParts[3])
        assertEquals("展会客户", createParts[4])
        port.emit("label.action_result", """{"requestId":"${createParts[0]}","action":"create","labelId":"chatdesk-1","chatJid":"","ok":true,"message":"已创建 WhatsApp 列表"}""")
        await { port.labelsViews.size >= 4 }
        manager.labelAction("delete", "l2")
        await { port.labelActions.any { it.split("|").getOrNull(1) == "delete" } }
        val deleteId = port.labelActions.first { it.split("|").getOrNull(1) == "delete" }.substringBefore('|')
        port.emit("label.action_result", """{"requestId":"$deleteId","action":"delete","labelId":"l2","chatJid":"","ok":true,"message":"已删除 WhatsApp 列表"}""")
        await { port.labelsViews.size >= 5 }

        manager.setLocalNote(jid, "来自展会的客户，只记在本机")
        assertEquals("来自展会的客户，只记在本机", manager.cache.localNotes[jid])
        manager.setLocalNote(jid, "  ")
        assertNull(manager.cache.localNotes[jid])

        manager.setMediaHidden(jid, true)
        assertEquals(true, manager.cache.mediaVisibility[jid])
        manager.setMediaHidden(jid, false)
        assertNull(manager.cache.mediaVisibility[jid])
    }

    @Test fun starAndClearDeleteChatOnlyChangeLocalProjectionAfterMatchingWhatsAppResult() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"star-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "star-target@s.whatsapp.net"
        port.emit("message.received", """{"id":"star-1","chatJid":"$jid","senderJid":"$jid","fromMe":false,"timestamp":1000,"text":"星标这条","msgType":"TEXT","ownJid":"star-owner@s.whatsapp.net"}""")
        await { manager.cache.messages[jid].orEmpty().any { it.id == "star-1" } }
        val line = manager.cache.messages[jid]!!.first { it.id == "star-1" }
        assertFalse(line.starred)
        manager.setStarred(jid, line, true)
        await { port.starRequests.size == 1 }
        assertTrue("$jid|star-1" in manager.pendingStars)
        assertFalse(manager.cache.messages[jid]!!.first { it.id == "star-1" }.starred)
        val starId = port.starRequests.single().substringBefore('|')
        port.emit("star.result", """{"requestId":"$starId","chatJid":"$jid","messageId":"star-1","starred":true,"ok":true,"message":"已标星"}""")
        await { manager.cache.messages[jid]!!.first { it.id == "star-1" }.starred }
        assertTrue(manager.pendingStars.isEmpty())
        port.emit("message.starred", """{"chatJid":"$jid","messageId":"star-1","starred":false,"fromMe":false}""")
        await { !manager.cache.messages[jid]!!.first { it.id == "star-1" }.starred }

        manager.performChatAction(jid, "clear")
        await { port.actions.any { it.third == "clear" } }
        assertTrue(manager.cache.messages[jid].orEmpty().isNotEmpty())
        val clearId = port.actions.first { it.third == "clear" }.first
        port.emit("chat.action_result", """{"requestId":"$clearId","chatJid":"$jid","action":"clear","ok":true}""")
        await { manager.cache.messages[jid].isNullOrEmpty() }
        assertTrue(manager.cache.threads.any { it.jid == jid })

        manager.performChatAction(jid, "delete")
        await { port.actions.any { it.third == "delete" } }
        val deleteId = port.actions.first { it.third == "delete" }.first
        port.emit("chat.action_result", """{"requestId":"$deleteId","chatJid":"$jid","action":"delete","ok":true}""")
        await { manager.cache.threads.none { it.jid == jid } }
    }

    @Test fun quotedReplyCreatesPendingWithQuotedPreviewThenDispatchesThroughBridge() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"quote-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "quote-target@s.whatsapp.net"
        port.emit("message.received", """{"id":"q-1","chatJid":"$jid","senderJid":"$jid","fromMe":false,"timestamp":1000,"text":"原始消息内容","msgType":"TEXT","ownJid":"quote-owner@s.whatsapp.net"}""")
        await { manager.cache.messages[jid].orEmpty().any { it.id == "q-1" } }

        assertTrue(manager.sendTextQuoted(jid, "回复引用内容", "q-1"))
        await { port.quotedSends.size == 1 }
        assertEquals("$jid|q-1|回复引用内容", port.quotedSends.single())
        val pending = manager.cache.messages[jid]!!.lastOrNull { it.text == "回复引用内容" }
        assertNotNull(pending)
        assertEquals("q-1", pending!!.quotedId)
        assertTrue(pending.quotedText.contains("原始消息内容"))
        // The fake port may already have returned its server id by the time this assertion runs.
        assertTrue(pending.status == "SENDING" || pending.status == "SENT")
        await { manager.cache.messages[jid]!!.any { it.id == "quoted-server-1" && it.status == "SENT" && it.quotedId == "q-1" } }

        port.emit("message.received", """{"id":"q-2","chatJid":"$jid","senderJid":"$jid","fromMe":false,"timestamp":2000,"text":"入站引用回复","msgType":"TEXT","quotedId":"q-1","quotedText":"原始消息内容","ownJid":"quote-owner@s.whatsapp.net"}""")
        await { manager.cache.messages[jid].orEmpty().any { it.id == "q-2" } }
        val inbound = manager.cache.messages[jid]!!.first { it.id == "q-2" }
        assertEquals("q-1", inbound.quotedId)
        assertEquals("原始消息内容", inbound.quotedText)
    }

    @Test fun whatsAppPrivacySettingsAreFetchedAndOnlyUpdatedAfterServerConfirmation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"privacy-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        manager.refreshPrivacy()
        await { port.privacyFetches.size == 1 }
        assertNull(manager.whatsappPrivacy)
        port.emit("privacy.result", """{"requestId":"x","ok":true,"readReceipts":"none","online":"match_last_seen","lastSeen":"contacts","profile":"contacts","status":"contacts","groupAdd":"contacts"}""")
        await { manager.whatsappPrivacy != null }
        assertEquals("none", manager.whatsappPrivacy!!.readReceipts)
        assertEquals("match_last_seen", manager.whatsappPrivacy!!.online)

        manager.setPrivacy("readreceipts", "all")
        await { port.privacySets.size == 1 }
        assertTrue("readreceipts" in manager.pendingPrivacy)
        assertEquals("none", manager.whatsappPrivacy!!.readReceipts) // unchanged until result
        val setId = port.privacySets.single().substringBefore('|')
        assertEquals("readreceipts|all", port.privacySets.single().substringAfter('|'))
        port.emit("privacy.set_result", """{"requestId":"$setId","category":"readreceipts","value":"all","ok":true,"message":"已开启 WhatsApp 已读回执"}""")
        await { manager.pendingPrivacy.isEmpty() }
        await { port.privacyFetches.size >= 2 }
        port.emit("privacy.result", """{"requestId":"y","ok":true,"readReceipts":"all","online":"all","lastSeen":"all","profile":"contacts","status":"contacts","groupAdd":"contacts"}""")
        await { manager.whatsappPrivacy?.readReceipts == "all" && manager.whatsappPrivacy?.online == "all" }
    }

    @Test fun disappearingTimersAndLinkPreviewsOnlyApplyAfterServerConfirmation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"ephemeral-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "ephemeral-target@s.whatsapp.net"
        manager.setEphemeral(jid, 86400)
        await { port.ephemeralSets.size == 1 }
        assertEquals("$jid|86400", port.ephemeralSets.single().substringAfter('|'))
        assertTrue(jid in manager.pendingEphemeral)
        assertNull(manager.ephemeralByChat[jid])
        val setId = port.ephemeralSets.single().substringBefore('|')
        port.emit("ephemeral.result", """{"requestId":"$setId","chatJid":"$jid","seconds":86400,"ok":true,"message":"WhatsApp 已确认消失消息：24 小时"}""")
        await { manager.ephemeralByChat[jid] == 86400 }
        assertTrue(manager.pendingEphemeral.isEmpty())
        port.emit("ephemeral.result", """{"requestId":"bad","chatJid":"$jid","seconds":0,"ok":false,"message":"WhatsApp 未确认消失消息设置：not admin"}""")
        await { manager.pendingEphemeral.isEmpty() }
        assertEquals(86400, manager.ephemeralByChat[jid]) // failure does not overwrite confirmed value

        manager.setDefaultEphemeral(604800)
        await { port.defaultEphemeralSets.size == 1 }
        assertEquals("604800", port.defaultEphemeralSets.single().substringAfter('|'))
        assertNull(manager.defaultEphemeralSeconds)
        port.emit("ephemeral.default_result", """{"requestId":"d","seconds":604800,"ok":true,"message":"ok"}""")
        await { manager.defaultEphemeralSeconds == 604800 }

        manager.setLinkPreviewsDisabled(true)
        await { port.linkPreviewSets.size == 1 }
        assertTrue(port.linkPreviewSets.single().endsWith("|true"))
        assertNull(manager.linkPreviewsDisabled)
        port.emit("linkpreviews.result", """{"requestId":"l","disabled":true,"ok":true,"message":"ok"}""")
        await { manager.linkPreviewsDisabled == true }
    }

    @Test fun avatarLookupDispatchesAndNotFoundOrFailureLeavesPlaceholderWithoutFakeImage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"avatar-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "avatar-target@s.whatsapp.net"
        manager.fetchAvatar(jid)
        await { port.avatarRequests.size == 1 }
        assertEquals(jid, port.avatarRequests.single().substringAfter('|'))
        port.emit("avatar.result", """{"requestId":"a","jid":"$jid","ok":true,"status":"not_found","url":"","pictureId":"","message":"对方未设置头像"}""")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(manager.avatarPaths.isEmpty())
        port.emit("avatar.result", """{"requestId":"b","jid":"$jid","ok":true,"status":"not_authorized","url":"","pictureId":"","message":""}""")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(manager.avatarPaths.isEmpty())
        port.emit("avatar.result", """{"requestId":"c","jid":"$jid","ok":false,"status":"error","url":"","pictureId":"","message":"WhatsApp 未返回头像信息"}""")
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(manager.avatarPaths.isEmpty())
    }

    @Test fun statusReceiveViewReactAndReplyStayOutOfNormalChats() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"status-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val author = "status-author@s.whatsapp.net"
        port.emit("status.received", """{"id":"st-1","senderJid":"$author","senderName":"发布者","timestamp":123456,"text":"今天状态","msgType":"TEXT","ownJid":"status-owner@s.whatsapp.net"}""")
        await { manager.statusUpdates.any { it.id == "st-1" } }
        val status = manager.statusUpdates.first { it.id == "st-1" }
        assertTrue(manager.cache.threads.none { it.jid == "status@broadcast" }) // status never materializes a normal chat thread
        assertEquals("今天状态", status.text)
        manager.markStatusViewed(status)
        await { port.statusViews.size == 1 }
        assertEquals("st-1|$author", port.statusViews.single().substringAfter('|'))
        assertTrue("st-1" in manager.pendingStatusViews)
        assertTrue("st-1" !in manager.viewedStatusIds)
        val viewId = port.statusViews.single().substringBefore('|')
        port.emit("status.view_result", """{"requestId":"$viewId","messageId":"st-1","ok":true,"message":"已向 WhatsApp 发送状态已看回执"}""")
        await { "st-1" in manager.viewedStatusIds }
        assertTrue(manager.pendingStatusViews.isEmpty())

        manager.reactStatus(status, "❤️")
        await { port.statusReactionsSent.size == 1 }
        assertEquals("$author|st-1|❤️", port.statusReactionsSent.single())
        await { manager.statusReactions["st-1"] == "❤️" }

        assertTrue(manager.replyToStatus(status, "感谢分享"))
        await { manager.cache.messages[author].orEmpty().any { it.text == "感谢分享" && it.fromMe } }
    }

    @Test fun statusPublishSendsExplicitRecipientsAndAddsOwnStatusOnlyAfterConfirmation() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"publish-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val a = "111@s.whatsapp.net"
        val b = "222@s.whatsapp.net"
        assertTrue(manager.publishStatusText("今天的状态", 0xFF1F8B7CL, listOf(a, b)))
        await { port.statusTextPosts.size == 1 }
        assertTrue(manager.pendingStatusPost)
        val parts = port.statusTextPosts.single().split("|")
        assertEquals("今天的状态", parts[1])
        assertEquals("4280257404", parts[2])
        assertEquals("$a,$b", parts[3])
        assertTrue(manager.statusUpdates.none { it.text == "今天的状态" }) // nothing added before receipt
        port.emit("status.sent", """{"requestId":"${parts[0]}","id":"st-own-1","text":"今天的状态","ok":true,"message":"WhatsApp 已确认发布状态（2 位接收人）"}""")
        await { !manager.pendingStatusPost }
        val own = manager.statusUpdates.firstOrNull { it.id == "st-own-1" }
        assertNotNull(own)
        assertEquals("我", own!!.senderName)
        assertEquals("今天的状态", own.text)
        assertFalse(manager.publishStatusText("另一条", 0xFF1F8B7CL, emptyList<Nothing>())) // no recipients -> rejected locally
        assertFalse(manager.publishStatusText("   ", 0xFF1F8B7CL, listOf(a)))
    }

    @Test fun statusMediaDownloadUsesStatusBroadcastAndStoresLocalPathOnSuccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"status-media-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val author = "status-media-author@s.whatsapp.net"
        port.emit("status.received", """{"id":"st-img-1","senderJid":"$author","senderName":"摄影师","timestamp":999,"text":"海边日落","msgType":"IMAGE","ownJid":"status-media-owner@s.whatsapp.net"}""")
        await { manager.statusUpdates.any { it.id == "st-img-1" } }
        val status = manager.statusUpdates.first { it.id == "st-img-1" }
        manager.downloadStatusMedia(status)
        await { port.downloads.any { it == "status@broadcast|st-img-1|IMAGE" } }
        await { manager.statusMediaPaths["st-img-1"]?.let { File(it).isFile } == true }
        val path = manager.statusMediaPaths["st-img-1"]!!
        assertEquals("test downloaded bytes", File(path).readText())
        assertTrue(manager.pendingStatusMedia.isEmpty())
        File(path).delete()
    }
    @Test fun realManagerUsesInjectedPortAndAppliesServerReceiptWithoutWritingLocalWorkspace() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"test-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        assertTrue(manager.sendText("test-target@s.whatsapp.net", "  原入口发送  "))
        await { manager.cache.messages["test-target@s.whatsapp.net"].orEmpty().any { it.id == "server-test-1" } }
        assertEquals(listOf("test-target@s.whatsapp.net" to "原入口发送"), port.sends.toList())
        assertEquals("SENT", manager.cache.messages["test-target@s.whatsapp.net"]!!.single().status)
        port.emit("message.receipt", """{"chatJid":"test-target@s.whatsapp.net","ids":["server-test-1"],"status":"READ","timestamp":1}""")
        await { manager.cache.messages["test-target@s.whatsapp.net"]!!.single().status == "READ" }
        port.emit("bridge.state", """{"state":"disconnected"}""")
        await { !manager.state.connected }
        assertFalse(manager.sendText("test-target@s.whatsapp.net", "不能外发"))
        assertEquals(1, port.sends.size)
    }
    @Test fun actualManagerDispatchesSevenAttachmentTypesAndFailedImageCanBeRetried() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"attachment-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val file = java.io.File.createTempFile("fixture-", ".bin", context.cacheDir).apply { writeText("test bytes, not a real upload") }
        val jid = "attachment-target@s.whatsapp.net"
        assertTrue(manager.sendImage(jid, file.path, "图片说明", "image/jpeg"))
        await { port.contents.size == 1 && manager.cache.messages[jid].orEmpty().any { it.id == "media-1" } }
        assertTrue(manager.sendVideo(jid, file.path, "视频说明", "video/mp4", 3))
        await { port.contents.size == 2 }
        assertTrue(manager.sendDocument(jid, file.path, "作为文件.mp4", "video/mp4", "文件说明"))
        await { port.contents.size == 3 }
        assertTrue(manager.sendAudio(jid, file.path, 4))
        await { port.contents.size == 4 }
        assertTrue(manager.sendLocation(jid, 31.0, 121.0, "确认的位置"))
        await { port.contents.size == 5 }
        assertTrue(manager.sendContact(jid, "确认的名片", "+8613800000000"))
        await { port.contents.size == 6 }
        assertTrue(manager.sendPoll(jid, "选哪个？", listOf("甲", "乙"), 1))
        await { port.contents.size == 7 }
        assertTrue(port.contents[0].second is OutboundContent.Image)
        assertTrue(port.contents[1].second is OutboundContent.Video)
        assertTrue(port.contents[2].second is OutboundContent.Document)
        assertTrue(port.contents[3].second is OutboundContent.Audio)
        assertTrue(port.contents[4].second is OutboundContent.Location)
        assertTrue(port.contents[5].second is OutboundContent.Contact)
        assertTrue(port.contents[6].second is OutboundContent.Poll)
        assertTrue(port.contents.all { it.first == jid })
        port.fail = true
        manager.sendImage(jid, file.path, "失败保留说明", "image/jpeg")
        await { manager.cache.messages[jid].orEmpty().any { it.status == "FAILED" } }
        val failed = manager.cache.messages[jid]!!.first { it.status == "FAILED" }
        port.fail = false
        manager.retryMessage(jid, failed)
        await { manager.cache.messages[jid].orEmpty().any { it.id == "media-9" } }
        assertEquals(9, port.contents.size)
        file.delete()
    }

    @Test fun rejectedAttachmentsDoNotCreatePendingOrCallPort() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        val jid = "rejected-target@s.whatsapp.net"
        val file = java.io.File.createTempFile("attachment-", ".bin", context.cacheDir).apply { writeText("fixture") }
        try {
            val before = manager.cache
            assertFalse(manager.sendImage(jid, file.path, "", "image/jpeg"))
            assertFalse(manager.sendDocument(jid, file.path, "file", "", ""))
            assertFalse(manager.sendAudio(jid, file.path, 1))
            assertFalse(manager.sendVideo(jid, file.path, "", "", 1))
            assertFalse(manager.sendLocation(jid, 0.0, 0.0))
            assertFalse(manager.sendContact(jid, "name", "+1234567890"))
            assertFalse(manager.sendPoll(jid, "question", listOf("a", "b"), 1))
            assertEquals(before, manager.cache)
            port.emit("bridge.state", """{"state":"connected","ownJid":"rejected-owner@s.whatsapp.net"}""")
            await { manager.state.connected }
            val connectedCache = manager.cache
            val missing = java.io.File(context.cacheDir, "missing-${java.util.UUID.randomUUID()}").path
            for (invalidPath in listOf(missing, context.cacheDir.path)) {
                assertFalse(manager.sendImage(jid, invalidPath, "", ""))
                assertFalse(manager.sendDocument(jid, invalidPath, "", "", ""))
                assertFalse(manager.sendAudio(jid, invalidPath, 1))
                assertFalse(manager.sendVideo(jid, invalidPath, "", "", 1))
            }
            file.writeText("")
            assertFalse(manager.sendImage(jid, file.path, "", ""))
            assertFalse(manager.sendDocument(jid, file.path, "", "", ""))
            assertFalse(manager.sendAudio(jid, file.path, 1))
            assertFalse(manager.sendVideo(jid, file.path, "", "", 1))
            assertFalse(manager.sendLocation(jid, Double.NaN, 0.0))
            assertFalse(manager.sendLocation(jid, 0.0, 181.0))
            assertFalse(manager.sendContact(jid, "  ", "+1234567890"))
            assertFalse(manager.sendPoll(jid, " ", listOf("a", "b"), 1))
            assertFalse(manager.sendPoll(jid, "question", listOf("a", " "), 1))
            assertEquals(connectedCache, manager.cache)
            assertTrue(port.contents.isEmpty())
            assertTrue(port.sends.isEmpty())
        } finally { file.delete() }
    }

    @Test fun thrownPortFailureMarksPendingAndRetryFailedInsteadOfLeavingSending() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port().apply { throwOnSend = true }
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"throw-owner@s.whatsapp.net"}""")
        await { manager.state.connected }
        val jid = "throw-target@s.whatsapp.net"
        assertTrue(manager.sendLocation(jid, 31.0, 121.0))
        await { manager.cache.messages[jid].orEmpty().singleOrNull()?.status == "FAILED" }
        val failed = manager.cache.messages[jid]!!.single()
        manager.retryMessage(jid, failed)
        await { port.contents.size == 2 && manager.cache.messages[jid]!!.single().status == "FAILED" }
        port.throwOnSend = false
        manager.retryMessage(jid, manager.cache.messages[jid]!!.single())
        await { manager.cache.messages[jid]!!.single().id == "media-3" }
        assertEquals("SENT", manager.cache.messages[jid]!!.single().status)
    }

    @Test fun lateAttachmentAndRetryResultsCannotOverwriteAnotherAccountsPendingMessage() {
        for (retry in listOf(false, true)) {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val port = Port()
            val manager = ChatDeskBridgeManager.withPort(context, port)
            manager.start()
            port.emit("bridge.state", """{"state":"connected","ownJid":"old-owner@s.whatsapp.net"}""")
            await { manager.cache.ownJid == "old-owner@s.whatsapp.net" }
            val jid = "late-target@s.whatsapp.net"
            if (retry) {
                port.fail = true
                assertTrue(manager.sendLocation(jid, 31.0, 121.0))
                await { manager.cache.messages[jid].orEmpty().singleOrNull()?.status == "FAILED" }
                port.fail = false
            }
            val entered = CountDownLatch(1)
            val release = CountDownLatch(1)
            val returned = CountDownLatch(1)
            port.sendEntered = entered
            port.releaseSend = release
            port.sendReturned = returned
            try {
                if (retry) manager.retryMessage(jid, manager.cache.messages[jid]!!.single())
                else assertTrue(manager.sendLocation(jid, 31.0, 121.0))
                assertTrue(entered.await(5, TimeUnit.SECONDS))
                val oldLine = manager.cache.messages[jid]!!.single()
                port.emit("bridge.state", """{"state":"connected","ownJid":"new-owner@s.whatsapp.net"}""")
                await { manager.cache.ownJid == "new-owner@s.whatsapp.net" }
                // Deliberately collide IDs so an unguarded mark would corrupt the new account.
                val delegate = ChatDeskBridgeManager::class.java.getDeclaredField("cache\$delegate").apply { isAccessible = true }
                @Suppress("UNCHECKED_CAST")
                val cacheState = delegate.get(manager) as androidx.compose.runtime.MutableState<ChatDeskBridgeCache>
                cacheState.value = manager.cache.copy(messages = mapOf(jid to listOf(oldLine.copy(text = "new account pending"))))
                val newCache = manager.cache
                val scopeField = ChatDeskBridgeManager::class.java.getDeclaredField("scope").apply { isAccessible = true }
                val managerScope = scopeField.get(manager) as kotlinx.coroutines.CoroutineScope
                val inFlight = managerScope.coroutineContext[kotlinx.coroutines.Job]!!.children.toList()
                release.countDown()
                assertTrue(returned.await(5, TimeUnit.SECONDS))
                // Join the captured sender before draining, so the late callback is definitely posted.
                kotlinx.coroutines.runBlocking { inFlight.forEach { it.join() } }
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(newCache.messages[jid], manager.cache.messages[jid])
                assertEquals("new-owner@s.whatsapp.net", manager.cache.ownJid)
            } finally { release.countDown() }
        }
    }
}
