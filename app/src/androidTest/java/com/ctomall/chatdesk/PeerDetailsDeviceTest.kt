package com.ctomall.chatdesk

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Rule
import org.junit.Test
import java.io.File

class PeerDetailsDeviceTest {
    @get:Rule val compose = createComposeRule()
    @Test fun captureOriginalHierarchyWithUnknownFieldsExplicitlyLabelled() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val store = ChatDeskStore(instrumentation.targetContext)
        compose.setContent { WhatsAppPeerScreen(store, ConversationTarget.WhatsApp("123@s.whatsapp.net")) }
        compose.onNodeWithText("分享").assertExists()
        compose.onNodeWithText("搜索").assertExists()
        compose.waitForIdle()
        val device = UiDevice.getInstance(instrumentation)
        device.waitForIdle()
        val dir = File(instrumentation.targetContext.getExternalFilesDir(null), "v102-evidence").apply { mkdirs() }
        device.takeScreenshot(File(dir, "peer-details.png"))
        device.dumpWindowHierarchy(File(dir, "peer-details.xml"))
        compose.onNodeWithText("搜索").performClick()
        compose.onNodeWithText("搜索此聊天").assertExists()
        compose.onNodeWithText("关闭").performClick()
    }
}
