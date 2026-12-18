package com.ctomall.chatdesk

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class WuppDataTest {
    private fun data(vararg events: Pair<String,String>): WuppData {
        var d = WuppData()
        events.forEach { (type,json) -> d = reduceWuppData(d,type,json) }
        return d
    }

    @Test fun incomingAndOutgoingMessagesBuildChatAndUnreadState() {
        val d1 = data("CONNECTION_STATE" to """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""",
            "MESSAGE_UPSERT" to """{"id":"m1","chatJid":"123:2@s.whatsapp.net","senderJid":"123:2@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello","msgType":"TEXT"}""")
        val c = d1.chats.single()
        assertEquals("123@s.whatsapp.net",c.jid)
        assertEquals("Alice",c.name)
        assertEquals("hello",c.lastMessage)
        assertEquals(1,c.unread)
        assertEquals("999@s.whatsapp.net",d1.selfJid)
        assertEquals("hello",d1.messages[c.jid]!!.single().text)
        // live upsert of the same id replaces instead of duplicating
        val d2 = reduceWuppData(d1,"MESSAGE_UPSERT", """{"id":"m1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello updated","msgType":"TEXT"}""")
        assertEquals(1,d2.messages[c.jid]!!.size)
        assertEquals("hello updated",d2.messages[c.jid]!!.single().text)
        // own message does not increase unread
        val d3 = data("CONNECTION_STATE" to """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""",
            "MESSAGE_UPSERT" to """{"id":"m1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello","msgType":"TEXT"}""",
            "MESSAGE_UPSERT" to """{"id":"m2","chatJid":"123@s.whatsapp.net","senderJid":"999@s.whatsapp.net","isFromMe":true,"timestamp":1700000005000,"body":"my reply","msgType":"TEXT","deliveryStatus":"SENT"}""")
        val chat3 = d3.chats.single()
        assertEquals(1,chat3.unread)
        assertEquals("my reply",chat3.lastMessage)
        assertEquals(2,d3.messages[chat3.jid]!!.size)
        assertEquals("SENT",d3.messages[chat3.jid]!!.last().status)
    }

    @Test fun editReactionRevokeAndReceiptUpdateStoredMessage() {
        val base = data("MESSAGE_UPSERT" to """{"id":"m1","chatJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"original","msgType":"TEXT"}""",
            "MESSAGE_UPSERT" to """{"id":"m2","chatJid":"123@s.whatsapp.net","senderName":"Me","isFromMe":true,"timestamp":1700000001000,"body":"out","msgType":"TEXT","deliveryStatus":"SENT"}""")
        var d = reduceWuppData(base,"RECEIPT", """{"chatJid":"123@s.whatsapp.net","messageIds":["m2"],"receiptType":"DELIVERED"}""")
        assertEquals("DELIVERED",d.messages["123@s.whatsapp.net"]!!.last().status)
        d = reduceWuppData(d,"RECEIPT", """{"chatJid":"123@s.whatsapp.net","messageIds":["m2"],"receiptType":"READ"}""")
        assertEquals("READ",d.messages["123@s.whatsapp.net"]!!.last().status)
        d = reduceWuppData(d,"MESSAGE_EDIT", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m2","newBody":"out edited","editedAt":1700000002000}""")
        val edited = d.messages["123@s.whatsapp.net"]!!.last()
        assertEquals("out edited",edited.text)
        assertEquals(listOf("out"),edited.editHistory)
        assertTrue(edited.editedAt > 0)
        assertEquals("out edited",d.chats.single().lastMessage)
        d = reduceWuppData(d,"MESSAGE_REACTION", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m2","senderJid":"123@s.whatsapp.net","emoji":"👍"}""")
        assertEquals("👍",d.messages["123@s.whatsapp.net"]!!.last().reactions.values.single())
        d = reduceWuppData(d,"MESSAGE_REACTION", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m2","senderJid":"123@s.whatsapp.net","emoji":""}""")
        assertTrue(d.messages["123@s.whatsapp.net"]!!.last().reactions.isEmpty())
        d = reduceWuppData(d,"MESSAGE_REVOKE", """{"chatJid":"123@s.whatsapp.net","targetMessageId":"m2","revokedAt":1700000003000}""")
        assertTrue(d.messages["123@s.whatsapp.net"]!!.last().deleted)
        assertEquals("已撤回的消息",d.chats.single().lastMessage)
    }

    @Test fun historyBatchAndContactNamesPopulateReadModel() {
        var d = data("HISTORY_SYNC_BATCH" to """{"syncType":"RECENT","progress":42,"isFinal":false,"pushnames":[{"jid":"456@s.whatsapp.net","name":"Bob"}],"chats":[{"jid":"456@s.whatsapp.net","name":"Bob","isGroup":false,"unreadCount":2,"archived":true,"pinned":1,"lastTimestampMs":1700000100000}],"messages":[{"id":"h1","chatJid":"456@s.whatsapp.net","senderJid":"456@s.whatsapp.net","senderName":"Bob","isFromMe":false,"timestamp":1700000000000,"body":"earlier","msgType":"TEXT"},{"id":"h2","chatJid":"456@s.whatsapp.net","senderJid":"456@s.whatsapp.net","senderName":"Bob","isFromMe":false,"timestamp":1700000100000,"body":"later","msgType":"TEXT"}],"reactions":[],"revokes":[]}""")
        val c = d.chats.single()
        assertEquals("Bob",c.name)
        assertEquals(2,c.unread)
        assertEquals("later",c.lastMessage)
        assertEquals(1700000100000L,c.lastTimestamp)
        assertTrue(c.archived)
        assertEquals(1,c.pinned)
        assertEquals(2,d.messages[c.jid]!!.size)
        assertTrue(d.syncing)
        assertEquals(42,d.syncProgress)
        assertEquals("RECENT",d.syncType)
        d = reduceWuppData(d,"CONTACTS_SYNC_BATCH", """{"contacts":[{"jid":"456@s.whatsapp.net","name":"Bobby"}]}""")
        assertEquals("Bobby",d.chats.single().name)
        assertEquals("Bobby",d.names["456@s.whatsapp.net"])
        val empty = reduceWuppData(d,"CONNECTION_STATE", """{"state":"LOGGED_OUT"}""")
        assertTrue(empty.chats.isEmpty() && empty.messages.isEmpty())
    }

    @Test fun anotherAccountReplacesOldCache() {
        val d = data("CONNECTION_STATE" to """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""",
            "MESSAGE_UPSERT" to """{"id":"m1","chatJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello","msgType":"TEXT"}""")
        val switched = reduceWuppData(d,"CONNECTION_STATE", """{"state":"CONNECTED","ownJid":"888@s.whatsapp.net"}""")
        assertTrue(switched.messages.isEmpty())
        assertEquals("888@s.whatsapp.net",switched.selfJid)
    }

    @Test fun localOutboxStateAndOptimisticActionsAreStored() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val store = WuppDataStore.get(context)
        store.reset()
        val chat = "123@s.whatsapp.net"
        store.enqueueLocalText(chat,"m-out","hello","q1","456@s.whatsapp.net","quoted text")
        var m = store.message(chat,"m-out")!!
        assertEquals("PENDING",m.status)
        assertEquals("hello",m.text)
        assertEquals("quoted text",m.quotedBody)
        assertEquals("456@s.whatsapp.net",m.quotedSender)
        assertEquals("hello",store.data.chats.single().lastMessage)
        store.markOutbound(chat,"m-out","SENT")
        assertEquals("SENT",store.message(chat,"m-out")!!.status)
        store.markOutbound(chat,"m-out","FAILED","network down")
        m = store.message(chat,"m-out")!!
        assertEquals("FAILED",m.status)
        assertEquals("network down",m.failure)
        store.markOutbound(chat,"m-out","PENDING")
        store.applyLocalEdit(chat,"m-out","hello edited")
        assertEquals("hello edited",store.message(chat,"m-out")!!.text)
        assertEquals("hello edited",store.data.chats.single().lastMessage)
        store.applyLocalReaction(chat,"m-out","👍")
        assertEquals("👍",store.message(chat,"m-out")!!.reactions.values.single())
        store.applyLocalRevoke(chat,"m-out")
        assertTrue(store.message(chat,"m-out")!!.deleted)
        assertEquals("已撤回的消息",store.data.chats.single().lastMessage)
        store.reset()
    }

    @Test fun pollOptionsVotesAndLocalPollAreStored() {
        var d = data("MESSAGE_UPSERT" to """{"id":"p1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"午餐吃什么？","msgType":"POLL","pollOptions":["面","饭"],"pollSelectable":false}""")
        val poll = d.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("POLL",poll.msgType)
        assertEquals(listOf("面","饭"),poll.pollOptions)
        assertFalse(poll.pollSelectable)
        assertEquals("📊 午餐吃什么？",d.chats.single().lastMessage)
        d = reduceWuppData(d,"POLL_VOTE", """{"chatJid":"123@s.whatsapp.net","pollId":"p1","voter":"me","isFromMe":true,"options":["面"]}""")
        assertEquals(listOf("面"),d.messages["123@s.whatsapp.net"]!!.single().pollVotes["me"])
        d = reduceWuppData(d,"POLL_VOTE", """{"chatJid":"123@s.whatsapp.net","pollId":"p1","voter":"456@s.whatsapp.net","options":["饭"]}""")
        assertEquals(setOf("me","456@s.whatsapp.net"),d.messages["123@s.whatsapp.net"]!!.single().pollVotes.keys)
        d = reduceWuppData(d,"POLL_VOTE", """{"chatJid":"123@s.whatsapp.net","pollId":"p1","voter":"me","isFromMe":true,"options":[]}""")
        assertEquals(setOf("456@s.whatsapp.net"),d.messages["123@s.whatsapp.net"]!!.single().pollVotes.keys)
        d = reduceWuppData(d,"POLL_OPTIONS", """{"chatJid":"123@s.whatsapp.net","pollId":"p1","options":["面","饭","汤"]}""")
        assertEquals(listOf("面","饭","汤"),d.messages["123@s.whatsapp.net"]!!.single().pollOptions)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.applyLocalPoll("123@s.whatsapp.net","local-poll","喝什么？",listOf("茶","咖啡"),true)
        repo.applyLocalPollVote("123@s.whatsapp.net","local-poll",listOf("茶","咖啡"))
        val local = repo.message("123@s.whatsapp.net","local-poll")!!
        assertTrue(local.fromMe)
        assertEquals("SENT",local.status)
        assertTrue(local.pollSelectable)
        assertEquals(listOf("茶","咖啡"),local.pollVotes["me"])
        repo.reset()
    }

    @Test fun mediaMessageDownloadEventsAndLocalMediaAreStored() {
        var d = data("MESSAGE_UPSERT" to """{"id":"img1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"","caption":"看这张图","msgType":"IMAGE","mimeType":"image/jpeg","fileName":"photo.jpg","mediaPath":"","fileSize":2048}""")
        val msg = d.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("IMAGE",msg.msgType)
        assertEquals("photo.jpg",msg.fileName)
        assertEquals("image/jpeg",msg.mimeType)
        assertEquals("看这张图",msg.caption)
        assertTrue(msg.mediaPath.isBlank())
        d = reduceWuppData(d,"MEDIA_DOWNLOAD_STATUS", """{"messageId":"img1","chatJid":"123@s.whatsapp.net","status":"DOWNLOADING","reason":""}""")
        assertEquals("DOWNLOADING",d.messages["123@s.whatsapp.net"]!!.single().mediaStatus)
        d = reduceWuppData(d,"MEDIA_DOWNLOAD_STATUS", """{"messageId":"img1","chatJid":"123@s.whatsapp.net","status":"FAILED","reason":"expired"}""")
        assertEquals("FAILED",d.messages["123@s.whatsapp.net"]!!.single().mediaStatus)
        assertEquals("expired",d.messages["123@s.whatsapp.net"]!!.single().mediaError)
        d = reduceWuppData(d,"MEDIA_DOWNLOADED", """{"messageId":"img1","chatJid":"123@s.whatsapp.net","localPath":"/data/user/0/com.ctomall.chatdesk/files/media/img1.jpg","fileSize":2048,"mimeType":"image/jpeg","mediaType":"image","isViewOnce":false}""")
        val downloaded = d.messages["123@s.whatsapp.net"]!!.single()
        assertEquals("READY",downloaded.mediaStatus)
        assertEquals("/data/user/0/com.ctomall.chatdesk/files/media/img1.jpg",downloaded.mediaPath)
        assertEquals("IMAGE",downloaded.msgType)
        assertEquals(2048L,downloaded.fileSize)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.enqueueLocalMedia("123@s.whatsapp.net","out-img","IMAGE","image/png","截图.png","/cache/wupp_out/x.png",1234L,"说明")
        var local = repo.message("123@s.whatsapp.net","out-img")!!
        assertEquals("PENDING",local.status)
        assertEquals("IMAGE",local.msgType)
        assertEquals("image/png",local.mimeType)
        assertEquals("截图.png",local.fileName)
        assertEquals("说明",local.caption)
        repo.markOutbound("123@s.whatsapp.net","out-img","SENT")
        local = repo.message("123@s.whatsapp.net","out-img")!!
        assertEquals("SENT",local.status)
        repo.markMediaStatus("123@s.whatsapp.net","out-img","FAILED","offline")
        assertEquals("offline",repo.message("123@s.whatsapp.net","out-img")!!.mediaError)
        repo.reset()
    }

    @Test fun contactsProfilesBlockAndOwnProfileAreStored() {
        var d = data("CONNECTION_STATE" to """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""",
            "CONTACTS_SYNC_BATCH" to """{"contacts":[{"jid":"123@s.whatsapp.net","altJid":"456@lid","name":"Alice"}]}""")
        val contact = d.contacts["123@s.whatsapp.net"]!!
        assertEquals("Alice",contact.name)
        assertEquals("456@lid",contact.altJid)
        assertEquals("Alice",d.names["123@s.whatsapp.net"])
        d = reduceWuppData(d,"PROFILE_UPDATE", """{"jid":"123@s.whatsapp.net","altJid":"456@lid","avatarPath":"/files/avatars/123.jpg","aboutText":"咖啡爱好者","removed":false}""")
        val updated = d.contacts["123@s.whatsapp.net"]!!
        assertEquals("Alice",updated.name)
        assertEquals("/files/avatars/123.jpg",updated.avatarPath)
        assertEquals("咖啡爱好者",updated.about)
        d = reduceWuppData(d,"PROFILE_UPDATE", """{"jid":"123@s.whatsapp.net","altJid":"456@lid","removed":true}""")
        assertEquals("",d.contacts["123@s.whatsapp.net"]!!.avatarPath)
        assertEquals("",d.contacts["123@s.whatsapp.net"]!!.about)
        d = reduceWuppData(d,"PROFILE_UPDATE", """{"jid":"999@s.whatsapp.net","avatarPath":"/files/avatars/me.jpg","aboutText":"你好"}""")
        assertEquals("/files/avatars/me.jpg",d.ownProfile.avatarPath)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.ingest("CONNECTION_STATE", """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""")
        repo.ingest("CONTACTS_SYNC_BATCH", """{"contacts":[{"jid":"123@s.whatsapp.net","name":"Alice"}]}""")
        repo.applyOwnProfile(WuppProfile(ownJid="999@s.whatsapp.net",phone="+86 138 0000 0000",pushName="我",about="本机资料",avatarPath="/a.jpg",username="me"))
        assertEquals("我",repo.data.ownProfile.pushName)
        repo.applyContactProfile("123@s.whatsapp.net","/avatar.jpg","关于我")
        assertEquals("/avatar.jpg",repo.data.contacts["123@s.whatsapp.net"]!!.avatarPath)
        assertEquals("关于我",repo.data.contacts["123@s.whatsapp.net"]!!.about)
        repo.markBlocked("123@s.whatsapp.net",true)
        assertTrue(repo.data.contacts["123@s.whatsapp.net"]!!.blocked)
        repo.markBlocked("123@s.whatsapp.net",false)
        assertFalse(repo.data.contacts["123@s.whatsapp.net"]!!.blocked)
        repo.reset()
    }

    @Test fun groupsChannelsGroupMetaAndGroupInfoAreStored() {
        var d = data("GROUPS_SYNC_BATCH" to """{"groups":[{"jid":"12345-678@g.us","name":"项目群","topic":"","isCommunityParent":false,"parentGroupJid":"99999@g.us","isDefaultSubgroup":false}]}""",
            "NEWSLETTERS_SYNC_BATCH" to """{"channels":[{"jid":"123@newsletter","name":"更新频道","description":"产品动态","isMuted":true,"avatarPath":"/files/avatar/news.jpg"}]}""")
        val g = d.groups["12345-678@g.us"]!!
        assertEquals("项目群",g.name)
        assertEquals("99999@g.us",g.parentJid)
        assertEquals("项目群",d.names["12345-678@g.us"])
        val ch = d.channels["123@newsletter"]!!
        assertEquals("更新频道",ch.name)
        assertEquals("产品动态",ch.description)
        assertTrue(ch.muted)
        assertEquals("/files/avatar/news.jpg",ch.avatarPath)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"GROUP_NAME","jid":"12345-678@g.us","name":"新项目群"}""")
        assertEquals("新项目群",d.groups["12345-678@g.us"]!!.name)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"GROUP_ANNOUNCE","jid":"12345-678@g.us","locked":true}""")
        assertTrue(d.groups["12345-678@g.us"]!!.isAnnounce)
        assertTrue(d.groups["12345-678@g.us"]!!.isLocked)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.applyGroupInfo(WuppGroup(jid="12345-678@g.us",name="项目群",description="一个项目",isLocked=true,isAnnounce=false,participantCount=2,inviteLink="https://chat.whatsapp.com/x",participants=listOf(WuppParticipant("111@s.whatsapp.net",isAdmin=true),WuppParticipant("222@s.whatsapp.net",isSuperAdmin=true))))
        val stored = repo.data.groups["12345-678@g.us"]!!
        assertEquals("一个项目",stored.description)
        assertTrue(stored.isLocked)
        assertEquals(2,stored.participantCount)
        assertEquals(2,stored.participants.size)
        assertTrue(stored.infoFetchedAt > 0)
        assertTrue(repo.data.names["12345-678@g.us"] == "项目群")
        repo.reset()
    }

    @Test fun statusUpsertMediaDownloadReactionAndViewedAreStored() {
        var d = data("STATUS_UPSERT" to """{"id":"st1","chatJid":"status@broadcast","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"今天天气真好","msgType":"TEXT"}""")
        val s = d.statuses["st1"]!!
        assertEquals("Alice",s.senderName)
        assertEquals("今天天气真好",s.text)
        assertEquals("TEXT",s.msgType)
        assertFalse(s.viewed)
        d = reduceWuppData(d,"STATUS_UPSERT", """{"id":"st2","chatJid":"status@broadcast","senderJid":"456@s.whatsapp.net","senderName":"Bob","isFromMe":false,"timestamp":1700000001000,"body":"","caption":"海边的日落","msgType":"IMAGE","mimeType":"image/jpeg","fileName":"sunset.jpg","mediaPath":""}""")
        assertEquals("IMAGE",d.statuses["st2"]!!.msgType)
        assertEquals("海边的日落",d.statuses["st2"]!!.caption)
        d = reduceWuppData(d,"MEDIA_DOWNLOAD_STATUS", """{"messageId":"st2","chatJid":"status@broadcast","status":"DOWNLOADING","reason":""}""")
        assertEquals("DOWNLOADING",d.statuses["st2"]!!.mediaStatus)
        d = reduceWuppData(d,"MEDIA_DOWNLOADED", """{"messageId":"st2","chatJid":"status@broadcast","localPath":"/files/media/st2.jpg","fileSize":4096,"mimeType":"image/jpeg","mediaType":"image","isStatus":true}""")
        assertEquals("/files/media/st2.jpg",d.statuses["st2"]!!.mediaPath)
        assertEquals("READY",d.statuses["st2"]!!.mediaStatus)
        assertEquals(4096L,d.statuses["st2"]!!.fileSize)
        assertEquals("IMAGE",d.statuses["st2"]!!.msgType)
        d = reduceWuppData(d,"STATUS_REACTION", """{"targetMessageId":"st1","senderJid":"999@s.whatsapp.net","emoji":"❤️"}""")
        assertEquals("❤️",d.statuses["st1"]!!.reactions.values.single())
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.ingest("STATUS_UPSERT", """{"id":"st3","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000003000,"text":"hi","msgType":"TEXT"}""")
        repo.markStatusViewed("st3")
        assertTrue(repo.data.statuses["st3"]!!.viewed)
        repo.markStatusMedia("st3","FAILED","expired")
        assertEquals("FAILED",repo.data.statuses["st3"]!!.mediaStatus)
        assertEquals("expired",repo.data.statuses["st3"]!!.mediaError)
        repo.reset()
    }

    @Test fun chatPinMuteArchiveEventsAndLocalFlagsAreStored() {
        var d = data("MESSAGE_UPSERT" to """{"id":"m1","chatJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello","msgType":"TEXT"}""")
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"PIN","jid":"123@s.whatsapp.net","pinned":true}""")
        assertEquals(1,d.chats.single().pinned)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"MUTE","jid":"123@s.whatsapp.net","muted":true}""")
        assertTrue(d.chats.single().muted)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"ARCHIVE","jid":"123@s.whatsapp.net","archived":true}""")
        assertTrue(d.chats.single().archived)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"PIN","jid":"123@s.whatsapp.net","pinned":false}""")
        assertEquals(0,d.chats.single().pinned)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"MUTE","jid":"123@s.whatsapp.net","muted":false}""")
        assertFalse(d.chats.single().muted)
        d = reduceWuppData(d,"CHAT_META_UPDATE", """{"kind":"ARCHIVE","jid":"123@s.whatsapp.net","archived":false}""")
        assertFalse(d.chats.single().archived)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.ingest("MESSAGE_UPSERT", """{"id":"m1","chatJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello","msgType":"TEXT"}""")
        repo.applyChatFlags("123@s.whatsapp.net", archived = true, pinned = 1, muted = true)
        val chat = repo.data.chats.single()
        assertTrue(chat.archived); assertEquals(1, chat.pinned); assertTrue(chat.muted)
        repo.applyChatFlags("123@s.whatsapp.net", pinned = 0)
        assertEquals(0, repo.data.chats.single().pinned)
        assertTrue(repo.data.chats.single().muted)
        repo.reset()
    }

    @Test fun privacyPreferencesPersistAndToggle() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences("wupp_privacy",0)
        prefs.edit().clear().commit()
        val manager = WuppBridgeManager.get(context)
        val oldGhost = manager.ghostPresence
        val oldRead = manager.sendReadReceipts
        manager.updateGhostPresence(true)
        manager.updateSendReadReceipts(false)
        assertTrue(manager.ghostPresence)
        assertTrue(prefs.getBoolean("ghost_presence", false))
        assertFalse(manager.sendReadReceipts)
        assertFalse(prefs.getBoolean("send_read_receipts", true))
        manager.updateSendReadReceipts(true)
        manager.updateGhostPresence(false)
        assertTrue(manager.sendReadReceipts)
        assertFalse(manager.ghostPresence)
        manager.updateGhostPresence(oldGhost)
        manager.updateSendReadReceipts(oldRead)
    }

    @Test fun draftsQuickRepliesAndMessageSearchWorkLocally() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val jid = "123@s.whatsapp.net"
        WuppLocalTools.setDraft(context, jid, "第一行\n第二行")
        assertEquals("第一行\n第二行", WuppLocalTools.getDraft(context, jid))
        WuppLocalTools.setDraft(context, jid, "")
        assertEquals("", WuppLocalTools.getDraft(context, jid))
        WuppLocalTools.resetQuickReplies(context)
        val defaults = WuppLocalTools.getQuickReplies(context)
        assertTrue(defaults.isNotEmpty())
        WuppLocalTools.saveQuickReplies(context, listOf("新常用语", "第二条"))
        assertEquals(listOf("新常用语", "第二条"), WuppLocalTools.getQuickReplies(context))
        WuppLocalTools.resetQuickReplies(context)
        assertEquals(defaults, WuppLocalTools.getQuickReplies(context))
        var d = data("MESSAGE_UPSERT" to """{"id":"s1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"今天天气真好","msgType":"TEXT"}""",
            "MESSAGE_UPSERT" to """{"id":"s2","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000001000,"body":"","caption":"会议纪要","msgType":"DOCUMENT","fileName":"report.pdf","mimeType":"application/pdf"}""")
        val list = d.messages["123@s.whatsapp.net"].orEmpty()
        assertEquals(2, list.size)
        assertEquals(listOf("s1"), WuppLocalTools.searchMessages(list, d, "天气").map { it.id })
        assertEquals(listOf("s2"), WuppLocalTools.searchMessages(list, d, "PDF").map { it.id })
        assertEquals(listOf("s1", "s2"), WuppLocalTools.searchMessages(list, d, "ALICE").map { it.id })
        assertEquals(2, WuppLocalTools.searchMessages(list, d, "").size)
        assertEquals(0, WuppLocalTools.searchMessages(list, d, "不存在").size)
    }

    @Test fun statusViewerReceiptsAndOfficialShareIntentsWork() {
        var d = data("STATUS_UPSERT" to """{"id":"own1","chatJid":"status@broadcast","senderJid":"999@s.whatsapp.net","senderName":"我","isFromMe":true,"timestamp":1700000000000,"body":"我的状态","msgType":"TEXT"}""")
        assertTrue(d.statuses["own1"]!!.viewers.isEmpty())
        d = reduceWuppData(d,"RECEIPT", """{"chatJid":"status@broadcast","receiptType":"READ","senderJid":"123@s.whatsapp.net","messageIds":["own1"],"timestamp":1700000005000}""")
        assertEquals(1700000005000L,d.statuses["own1"]!!.viewers["123@s.whatsapp.net"])
        d = reduceWuppData(d,"RECEIPT", """{"chatJid":"status@broadcast","receiptType":"PLAYED","senderJid":"456@s.whatsapp.net","messageIds":["own1"],"timestamp":1700000006000}""")
        assertEquals(2,d.statuses["own1"]!!.viewers.size)
        d = reduceWuppData(d,"RECEIPT", """{"chatJid":"status@broadcast","receiptType":"READ","senderJid":"123@s.whatsapp.net","messageIds":["other"],"timestamp":1700000007000}""")
        assertEquals(2,d.statuses["own1"]!!.viewers.size)
        val ti = WuppStatusShare.textStatusIntent("今天好")
        assertEquals(android.content.Intent.ACTION_SEND, ti.action)
        assertEquals("text/plain", ti.type)
        assertEquals("今天好", ti.getStringExtra(android.content.Intent.EXTRA_TEXT))
        val uri = android.net.Uri.parse("content://com.ctomall.chatdesk.fileprovider/wupp_cache/x.jpg")
        val mi = WuppStatusShare.mediaStatusIntent(uri,"image/jpeg","海边")
        assertEquals(android.content.Intent.ACTION_SEND, mi.action)
        assertEquals("image/jpeg", mi.type)
        assertEquals(uri, mi.extras?.get(android.content.Intent.EXTRA_STREAM))
        assertEquals("海边", mi.getStringExtra(android.content.Intent.EXTRA_TEXT))
        assertTrue(mi.flags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
    }

    @Test fun globalSearchAndPlaintextBackupRoundTripWork() {
        var d = data(
            "MESSAGE_UPSERT" to """{"id":"g1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"项目发布计划","msgType":"TEXT"}""",
            "MESSAGE_UPSERT" to """{"id":"g2","chatJid":"456@s.whatsapp.net","senderJid":"456@s.whatsapp.net","senderName":"Bob","isFromMe":false,"timestamp":1700000001000,"body":"周末徒步","msgType":"TEXT"}""",
            "CONTACTS_SYNC_BATCH" to """{"contacts":[{"jid":"123@s.whatsapp.net","name":"Alice"},{"jid":"456@s.whatsapp.net","name":"Bob"}]}""",
            "GROUPS_SYNC_BATCH" to """{"groups":[{"jid":"777@g.us","name":"项目讨论组"}]}""",
            "STATUS_UPSERT" to """{"id":"gs1","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000002000,"body":"项目状态更新","msgType":"TEXT"}"""
        )
        val r = WuppLocalTools.searchEverything(d, "项目")
        assertEquals(listOf("g1"), r.messages.map { it.message.id })
        assertEquals(1, r.groups.size)
        assertEquals(listOf("gs1"), r.statuses.map { it.id })
        assertEquals(1, WuppLocalTools.searchEverything(d, "Bob").contacts.size)
        assertEquals(0, WuppLocalTools.searchEverything(d, "").total)
        val encoded = WuppBackup.encode(d, exportedAt = 123456789L)
        assertTrue(encoded.contains("\"formatVersion\":1"))
        val decoded = WuppBackup.decode(encoded).getOrThrow()
        assertEquals("项目发布计划", decoded.messages["123@s.whatsapp.net"]!!.single().text)
        assertEquals("Alice", decoded.contacts["123@s.whatsapp.net"]!!.name)
        assertEquals("项目讨论组", decoded.groups["777@g.us"]!!.name)
        assertEquals("项目状态更新", decoded.statuses["gs1"]!!.text)
        assertTrue(WuppBackup.decode("not json").isFailure)
        val context: Context = ApplicationProvider.getApplicationContext()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.ingest("MESSAGE_UPSERT", """{"id":"old","chatJid":"123@s.whatsapp.net","isFromMe":false,"timestamp":1700000000000,"body":"origin","msgType":"TEXT"}""")
        repo.replaceData(decoded.copy(syncing = true, syncProgress = 50))
        assertFalse(repo.data.syncing)
        assertEquals(0, repo.data.syncProgress)
        assertEquals(2, repo.data.messages.size)
        repo.reset()
    }
}
