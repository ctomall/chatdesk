package com.ctomall.chatdesk

import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w360dp-h800dp-xhdpi")
class FullWorkspaceTest {
    @get:Rule val compose = createComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before fun clearState() {
        context.getSharedPreferences("chatdesk_state",0).edit().clear().commit()
        context.getSharedPreferences("workspace_v2",0).edit().clear().commit()
    }

    @Test fun freshInstallStartsEmptyWithoutDemoData() {
        val store = ChatDeskStore(context)
        assertTrue(store.data.chats.isEmpty() && store.data.calls.isEmpty() && store.data.statuses.isEmpty())
        assertTrue(store.data.messages.isEmpty())
        assertTrue(store.data.settings.quickReplies.isEmpty())
        assertTrue(store.data.settings.greetingText.isEmpty() && store.data.settings.awayText.isEmpty())
        assertEquals("4.56.0", BuildConfig.VERSION_NAME)
        assertEquals(4056000, BuildConfig.VERSION_CODE)
        assertTrue(BuildConfig.VERSION_CODE > 4040000)
    }

    @Test fun localContactRecordFavoriteAndDialerAreRealLocalActions() {
        val store = ChatDeskStore(context)
        val id = store.addLocalContact("测试联系人","10086")!!
        assertNotNull(store.chat(id))
        assertTrue(store.data.chats.single().inContacts)
        store.toggleFavorite(id)
        assertTrue(store.chat(id)!!.favorite)
        store.sendText(id,"你好，本机记录")
        val entry = store.messages(id).single()
        assertEquals("你好，本机记录",entry.text)
        assertNull("本机记录不得伪造送达状态",entry.status)
        assertEquals("你好，本机记录",store.chat(id)!!.preview)
        store.blockChat(id)
        store.sendText(id,"blocked")
        assertEquals(1,store.messages(id).size)
        store.unblockChat(id)
        val app = context as Application
        store.startCall(store.chat(id)!!.toCallTarget())
        val started = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_DIAL,started.action)
        assertEquals("tel:10086",started.dataString)
        assertEquals("dial",store.data.calls.single().dir)
        store.endCall()
        assertNull(store.call)
    }

    @Test fun statusAndResetWorkOnLocalData() {
        val store = ChatDeskStore(context)
        store.publishStatus("今天的想法","forest")
        val story = store.data.statuses.single()
        assertEquals("今天的想法",story.caption)
        assertEquals("forest",story.bg)
        assertEquals(0,store.storyIndex)
        store.clearCalls()
        store.resetDemoData()
        assertTrue(store.data.chats.isEmpty() && store.data.statuses.isEmpty() && store.data.messages.isEmpty())
        assertTrue(store.data.settings.quickReplies.isEmpty())
    }

    @Test fun v220LocalRecordsAreMigratedWithoutSampleContacts() {
        val w = context.getSharedPreferences("workspace_v2",0)
        val personKey = "person:11111111-2222-3333-4444-555555555555"
        w.edit()
            .putString("theme","dark")
            .putString(personKey,JSONObject().put("name","旧版联系人").put("phone","12345").put("favorite",true).toString())
            .putString("entry:m1",JSONObject().put("kind","thread:$personKey").put("body","旧版文字").put("time",1000L).toString())
            .putString("entry:q1",JSONObject().put("kind","常用语").put("body","常用一句").put("time",1100L).toString())
            .putString("entry:s1",JSONObject().put("kind","story").put("body",JSONObject().put("text","旧版近况").put("bg","sunset").toString()).put("time",1200L).toString())
            .putString("entry:d1",JSONObject().put("kind","草稿").put("body","旧版草稿").put("time",1300L).toString())
            .commit()
        val store = ChatDeskStore(context)
        assertEquals("dark",store.data.settings.theme)
        val contact = store.data.chats.first { it.kind=="contact" }
        assertEquals("旧版联系人",contact.name)
        assertEquals("12345",contact.phone)
        assertTrue(contact.favorite)
        assertEquals("旧版文字",store.messages(contact.id).single().text)
        assertEquals(listOf("常用一句"),store.data.settings.quickReplies)
        assertEquals("旧版近况",store.data.statuses.single().caption)
        assertEquals("sunset",store.data.statuses.single().bg)
        assertTrue(store.data.chats.any { it.id=="local-drafts" && store.messages(it.id).single().text=="旧版草稿" })
        assertTrue(store.data.chats.none { it.name=="Nora Lin" || it.name=="Ctomall 团队" })
    }

    @Test fun fullUiPagesOpenAndLocalContactCanChat() {
        val store = ChatDeskStore(context)
        val controller = UpdateController(context)
        controller.hasChecked = true
        compose.setContent { ChatDeskApp(store,controller) {} }
        compose.onNodeWithText("还没有 WhatsApp 会话").assertExists()
        // Keep original navigation slots, without pretending local pages are WhatsApp features.
        compose.onNodeWithText("工具").assertExists()
        compose.onNodeWithText("本机通话").assertExists()
        compose.onNodeWithText("本机近况").assertExists()
        compose.onNodeWithText("已归档").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("没有已归档会话").assertExists()
        compose.onNodeWithText("返回全部会话").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("还没有 WhatsApp 会话").assertExists()
        compose.onNodeWithText("新建会话").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("发 WhatsApp 消息").assertExists()
        compose.onNodeWithText("新建本机记录").assertExists()
        compose.onNodeWithText("新建本机记录").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("新建本机联系人").assertExists()
        compose.onNodeWithText("新建本机联系人").performClick()
        compose.waitForIdle()
        // Leave the sheet through the store, then exercise the restored full navigation tree.
        compose.runOnIdle { store.dismissTransientOverlays() }
        val settings = listOf("devices" to "已关联的设备","account" to "账户","privacy" to "隐私","lists" to "列表","chats" to "聊天","activity" to "活动","notifications" to "通知","storage" to "存储空间和数据","social" to "社交关联")
        compose.runOnIdle { store.navigate(Screen.Settings) }
        compose.waitForIdle()
        compose.onNodeWithText("本机用户").assertExists()
        for ((key,title) in settings) {
            compose.runOnIdle { store.navigate(Screen.SettingsDetail(key)) }
            compose.waitForIdle()
            compose.onAllNodesWithText(title).onFirst().assertExists()
            compose.runOnIdle { store.goBack() }
            compose.waitForIdle()
        }
        val features = listOf("catalog" to "目录","promo" to "推广","quickReplies" to "快速回复","greeting" to "问候消息","away" to "离开消息","bridgeGuide" to "功能与用法")
        for ((key,title) in features) {
            compose.runOnIdle { store.navigate(Screen.Feature(key)) }
            compose.waitForIdle()
            compose.onAllNodesWithText(title).onFirst().assertExists()
            compose.runOnIdle { store.goBack() }
            compose.waitForIdle()
        }
        compose.runOnIdle { store.navigate(Screen.Feature("bridgeGuide")) }
        compose.waitForIdle()
        compose.onNodeWithText("发消息").assertExists()
        compose.onNodeWithText("接收媒体").assertExists()
        compose.onNodeWithText("草稿、归档、未读与状态").assertExists()
        compose.onNodeWithText("去聊天列表").assertExists()
        compose.runOnIdle { store.goBack() }
        compose.waitForIdle()
        compose.runOnIdle { store.openSheet(SheetKind.Profile) }
        compose.waitForIdle()
        compose.onNodeWithText("WhatsApp 资料（真实后端）").assertExists()
        compose.onNodeWithText("更新 WhatsApp 推送名称").assertExists()
        compose.onNodeWithText("清除 WhatsApp 个性签名").assertExists()
        compose.runOnIdle { store.dismissTransientOverlays() }
        compose.waitForIdle()
        compose.runOnIdle { store.switchTab(TabId.Tools) }
        compose.waitForIdle()
        compose.onNodeWithText("拓展你的业务").assertExists()
        compose.onNodeWithText("管理你的账户").assertExists()
        compose.onNodeWithText("本机工作台（非 WhatsApp）").assertDoesNotExist()
        compose.runOnIdle { store.switchTab(TabId.Chats) }
        compose.waitForIdle()
        val id = store.addLocalContact("本机联系人","67890")!!
        compose.runOnIdle { store.openChat(id) }
        compose.waitForIdle()
        compose.onAllNodesWithText("本机联系人").onFirst().assertExists()
        compose.onNodeWithText("还没有本机记录").assertExists()
        compose.runOnIdle { store.sendText(id,"这是一条本机记录") }
        compose.waitForIdle()
        compose.onNodeWithText("这是一条本机记录").assertExists()
        compose.onAllNodesWithText("本机").onFirst().assertExists()
    }

    @Test fun originalDetailEntryRecognizesWhatsAppTargetWithoutCreatingLocalRecord() {
        val store = ChatDeskStore(context)
        compose.setContent { ConversationScreen(store, ConversationTarget.WhatsApp("123@s.whatsapp.net")) }
        compose.onNodeWithText("会话不存在").assertDoesNotExist()
        compose.onNodeWithText("未连接 WhatsApp，暂时不能发送").assertExists()
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").performTextInput("离线草稿保留")
        compose.onNodeWithContentDescription("发送 WhatsApp 消息").performClick()
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").assertTextEquals("离线草稿保留")
        compose.runOnIdle {
            assertTrue(store.data.chats.isEmpty())
            assertTrue(store.data.messages.isEmpty())
        }
    }

    @Test fun whatsAppPeerDetailsDoesNotInventPresenceOrUseLocalContactRecord() {
        val store = ChatDeskStore(context)
        compose.setContent { WhatsAppPeerScreen(store, ConversationTarget.WhatsApp("123@s.whatsapp.net")) }
        compose.onNodeWithContentDescription("返回").assertExists()
        compose.onAllNodesWithText("+123").onFirst().assertExists()
        compose.onNodeWithText("WhatsApp 联系人").assertExists()
        compose.onNodeWithText("在线").assertDoesNotExist()
        compose.runOnIdle { assertTrue(store.data.chats.isEmpty()) }
    }

    @Test fun v203DemoIsDiscardedButUserWrittenMessagesSurvive() {
        val msg = JSONObject().put("id","m-12345678-a").put("from","me").put("type","text").put("text","旧版我写的").put("time","09:30")
        val stock = JSONObject().put("id","m-nora-2").put("from","me").put("type","text").put("text","昨天 18:44").put("time","昨天 18:44")
        val arr = org.json.JSONArray().put(stock).put(msg)
        val root = JSONObject()
            .put("schemaVersion",1)
            .put("chats",org.json.JSONArray().put(JSONObject().put("id","nora").put("kind","contact").put("name","Nora Lin")))
            .put("messages",JSONObject().put("nora",arr))
            .put("statuses",org.json.JSONArray().put(JSONObject().put("id","status-12345678-a").put("caption","旧版我发的近况").put("bg","ocean")))
            .put("settings",JSONObject().put("theme","dark").put("greetingText","自定义问候").put("awayText","").put("quickReplies",org.json.JSONArray().put("好的，收到！").put("我的常用语")))
        context.getSharedPreferences("chatdesk_state",0).edit().putString("state_v1",root.toString()).commit()
        val store = ChatDeskStore(context)
        val notes = store.data.chats.single()
        assertEquals("旧版本机记录",notes.name)
        assertEquals("旧版我写的",store.messages(notes.id).single().text)
        assertTrue(store.data.chats.none { it.name=="Nora Lin" })
        assertEquals("旧版我发的近况",store.data.statuses.single().caption)
        assertEquals(listOf("我的常用语"),store.data.settings.quickReplies)
        assertEquals("自定义问候",store.data.settings.greetingText)
        assertEquals("",store.data.settings.awayText)
    }
}
