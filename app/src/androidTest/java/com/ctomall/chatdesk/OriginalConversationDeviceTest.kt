package com.ctomall.chatdesk

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import com.ctomall.chatdesk.bridge.BridgeEventListener
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Device UI evidence using a test-only bridge. Does not sign into WhatsApp or ship an in-app demo mode. */
class OriginalConversationDeviceTest {
    @get:Rule val compose = createComposeRule()
    private class Port : ChatBridgePort {
        override val loaded = true
        lateinit var listener: BridgeEventListener
        val sent = java.util.concurrent.CopyOnWriteArrayList<String>()
        private val nextServerId = java.util.concurrent.atomic.AtomicInteger(0)
        override fun init(directory: String, listener: BridgeEventListener): Boolean { this.listener = listener; return true }
        override fun connect() {}
        override fun sendText(chatJid: String, text: String): String? { sent += text; return "device-test-server-${nextServerId.incrementAndGet()}" }
        override fun send(chatJid: String, content: OutboundContent): String? { sent += content.toString(); return "device-test-media-${nextServerId.incrementAndGet()}" }
        fun connected() = listener.onEvent("bridge.state", JSONObject().put("schema", 1).put("type", "bridge.state").put("payload", JSONObject().put("state", "connected").put("ownJid", "device-test-owner@s.whatsapp.net")).toString())
    }
    @Test fun originalAttachmentsQuickReplyAndCameraCancelOnRealAndroidRuntime() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val port = Port()
        lateinit var manager: ChatDeskBridgeManager
        instrumentation.runOnMainSync { manager = ChatDeskBridgeManager.withPort(context, port); manager.start(); port.connected() }
        instrumentation.waitForIdleSync()
        val store = ChatDeskStore(context)
        compose.setContent { ChatDeskBridgeStyledChatDetailScreen(store, "device-test-target@s.whatsapp.net", manager) }
        val device = UiDevice.getInstance(instrumentation)
        val output = File(context.getExternalFilesDir(null), "v102-evidence").apply { mkdirs() }
        fun snap(name: String) {
            // Compose semantics can be ready one frame before the window is actually drawn on the
            // display (and system-camera dismissal also animates). Wait for a stable frame before
            // treating a UiDevice screenshot as visual evidence.
            device.waitForIdle()
            Thread.sleep(900)
            device.waitForIdle()
            device.takeScreenshot(File(output, name))
        }
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").assertExists()
        compose.waitForIdle()
        device.waitForIdle()
        snap("chat.png")
        compose.onNodeWithContentDescription("会话选项").performClick()
        compose.onNodeWithText("添加到联系人").assertExists()
        device.waitForIdle()
        snap("original-menu.png")
        compose.onNodeWithText("搜索").performClick()
        compose.onNodeWithText("搜索聊天内容").assertExists()
        snap("chat-search.png")
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithContentDescription("添加附件").performClick()
        compose.waitForIdle()
        for (name in listOf("文档", "相机", "相册", "目录", "快速回复", "位置", "联系人", "投票")) compose.onAllNodesWithText(name).onFirst().assertExists()
        device.waitForIdle()
        snap("attachments.png")
        compose.onNodeWithText("快速回复").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("点选一条，内容会填入输入框，确认后再发送").assertExists()
        device.waitForIdle()
        snap("quick-replies.png")
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("相机").performClick()
        instrumentation.waitForIdleSync()
        assertTrue("System camera must actually open before cancellation", device.wait(Until.hasObject(By.pkg("com.android.camera2")), 10000))
        snap("system-camera.png")
        // This emulator provides camera2; cancel back rather than taking or transmitting a personal photo.
        device.pressBack()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").assertExists()
        assertTrue("Opening/cancelling a picker must never send", port.sent.isEmpty())
        snap("camera-cancel.png")
        compose.onNodeWithContentDescription("相机").performClick()
        assertTrue(device.wait(Until.hasObject(By.pkg("com.android.camera2")), 10000))
        device.dumpWindowHierarchy(File(output, "camera-controls.xml"))
        val shutter = device.wait(Until.findObject(By.res("com.android.camera2", "shutter_button")), 5000)
        assertNotNull("Camera shutter control must exist", shutter)
        shutter.click()
        val done = device.wait(Until.findObject(By.res("com.android.camera2", "done_button")), 10000)
        assertNotNull("Camera confirmation control must exist", done)
        done.click()
        compose.waitUntil(10000) { compose.onAllNodesWithText("确认发送").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("待发送图片预览").assertExists()
        assertTrue("Taking a photo must not send before confirmation", port.sent.isEmpty())
        snap("camera-preview.png")
        compose.onNodeWithText("发送").performClick()
        compose.waitUntil(10000) { port.sent.size == 1 }
        assertTrue(port.sent.single().contains("Image("))
        compose.waitUntil(10000) { compose.onAllNodesWithText("确认发送").fetchSemanticsNodes().isEmpty() }
        compose.waitForIdle()
        snap("camera-sent-test-port.png")
    }
}
