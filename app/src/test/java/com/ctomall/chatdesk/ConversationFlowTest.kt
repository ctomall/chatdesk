package com.ctomall.chatdesk

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.ctomall.chatdesk.bridge.BridgeEventListener
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ConversationFlowTest {
    @get:Rule val compose = createComposeRule()
    private class Port : ChatBridgePort {
        override val loaded = true
        lateinit var listener: BridgeEventListener
        val sent = java.util.concurrent.CopyOnWriteArrayList<Pair<String, String>>()
        override fun init(directory: String, listener: BridgeEventListener): Boolean { this.listener = listener; return true }
        override fun connect() {}
        override fun sendText(chatJid: String, text: String): String? { sent += chatJid to text; return "flow-server-1" }
        override fun send(chatJid: String, content: OutboundContent): String? = error("unexpected attachment send")
        fun emit(type: String, payload: String) = listener.onEvent(type, JSONObject().put("schema", 1).put("type", type).put("payload", JSONObject(payload)).toString())
    }
    @Test fun actualConversationComposerSendsThroughManagerThenReceiptUpdatesSameBubble() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"flow-owner@s.whatsapp.net"}""")
        shadowOf(Looper.getMainLooper()).idle()
        val store = ChatDeskStore(context)
        compose.setContent { ChatDeskBridgeStyledChatDetailScreen(store, "flow-target@s.whatsapp.net", manager) }
        compose.onNodeWithContentDescription("相机").assertExists()
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").performTextInput("从原输入栏发出")
        compose.onNodeWithContentDescription("发送 WhatsApp 消息").performClick()
        compose.waitUntil(5000) { port.sent.size == 1 }
        compose.waitForIdle()
        compose.onNodeWithText("从原输入栏发出").assertExists()
        assertEquals(listOf("flow-target@s.whatsapp.net" to "从原输入栏发出"), port.sent.toList())
        port.emit("message.receipt", """{"chatJid":"flow-target@s.whatsapp.net","ids":["flow-server-1"],"status":"READ","timestamp":1}""")
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onNodeWithText("已读").assertExists()
        assertTrue(store.data.messages.isEmpty())
        compose.onNodeWithContentDescription("会话选项").performClick()
        compose.onNodeWithText("添加到联系人").assertExists()
        compose.onNodeWithText("搜索").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.onNodeWithText("搜索聊天内容").assertExists()
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithContentDescription("添加附件").performClick()
        compose.waitForIdle()
        for (label in listOf("文档", "相机", "相册", "目录", "快速回复", "位置", "联系人", "投票")) compose.onAllNodesWithText(label).onFirst().assertExists()
        compose.onNodeWithText("快速回复").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("点选一条，内容会填入输入框，确认后再发送").assertExists()
        assertEquals(1, port.sent.size)
    }

    @Test fun disconnectAfterTypingKeepsDraftAndNeverDispatchesSend() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val port = Port()
        val manager = ChatDeskBridgeManager.withPort(context, port)
        manager.start()
        port.emit("bridge.state", """{"state":"connected","ownJid":"offline-flow-owner@s.whatsapp.net"}""")
        shadowOf(Looper.getMainLooper()).idle()
        val store = ChatDeskStore(context)
        compose.setContent { ChatDeskBridgeStyledChatDetailScreen(store, "offline-target@s.whatsapp.net", manager) }
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").performTextInput("断网后不能丢")
        port.emit("bridge.state", """{"state":"disconnected"}""")
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("发送 WhatsApp 消息").performClick()
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").assertTextEquals("断网后不能丢")
        compose.runOnIdle { assertTrue(port.sent.isEmpty()); assertTrue(store.data.messages.isEmpty()) }
    }
}
