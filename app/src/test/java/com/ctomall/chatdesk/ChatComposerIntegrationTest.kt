package com.ctomall.chatdesk

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class ChatComposerIntegrationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun originalComposerDispatchesWhatsAppTextEmojiRepliesAndAttachmentsWithoutLocalSave() {
        var sent = ""
        var attachments = 0
        var cameras = 0
        compose.setContent {
            var draft by remember { mutableStateOf("") }
            ChatComposer(draft, { draft = it }, { sent = draft; draft = "" },
                onEmoji = { draft += "👍" }, onAttach = { attachments++ },
                onCamera = { cameras++ }, localOnly = false)
        }
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").performTextInput("测试消息")
        compose.onNodeWithContentDescription("表情").performClick()
        compose.onNodeWithContentDescription("相机").performClick()
        compose.onNodeWithContentDescription("添加附件").performClick()
        compose.runOnIdle { assertEquals(1, attachments); assertEquals(1, cameras); assertEquals("", sent) }
        compose.onNodeWithContentDescription("发送 WhatsApp 消息").performClick()
        compose.runOnIdle { assertEquals("测试消息👍", sent) }
        compose.onNodeWithContentDescription("WhatsApp 消息输入框").assertTextEquals("")
    }

    @Test fun sameComposerCanSaveLocalNoteWithoutPretendingToSendWhatsApp() {
        var saved = ""
        compose.setContent {
            var draft by remember { mutableStateOf("") }
            ChatComposer(draft, { draft = it }, { saved = draft }, {}, {}, {}, localOnly = true)
        }
        compose.onNodeWithContentDescription("本机记录输入框").performTextInput("只记本机")
        compose.onNodeWithContentDescription("发送 WhatsApp 消息").assertDoesNotExist()
        compose.onNodeWithContentDescription("保存本机记录").performClick()
        compose.runOnIdle { assertEquals("只记本机", saved) }
    }
}
