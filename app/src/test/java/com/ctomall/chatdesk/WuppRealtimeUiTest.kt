package com.ctomall.chatdesk

import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],qualifiers="w360dp-h800dp-xhdpi")
class WuppRealtimeUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun syncedChatListOpensReadOnlyMessageScreen() {
        val context: Context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("chatdesk_state",0).edit().clear().commit()
        val repo = WuppDataStore.get(context)
        repo.reset()
        repo.ingest("CONNECTION_STATE", """{"state":"CONNECTED","ownJid":"999@s.whatsapp.net"}""")
        repo.ingest("CONTACTS_SYNC_BATCH", """{"contacts":[{"jid":"123@s.whatsapp.net","name":"Alice"}]}""")
        repo.ingest("MESSAGE_UPSERT", """{"id":"m1","chatJid":"123@s.whatsapp.net","senderJid":"123@s.whatsapp.net","senderName":"Alice","isFromMe":false,"timestamp":1700000000000,"body":"hello from bridge","msgType":"TEXT"}""")
        repo.ingest("MESSAGE_UPSERT", """{"id":"m2","chatJid":"123@s.whatsapp.net","senderJid":"999@s.whatsapp.net","isFromMe":true,"timestamp":1700000005000,"body":"my local reply","msgType":"TEXT","deliveryStatus":"READ"}""")
        val store = ChatDeskStore(context)
        val controller = UpdateController(context).also { it.hasChecked = true }
        store.navigate(Screen.WuppChats)
        compose.setContent { ChatDeskApp(store,controller) {} }
        compose.waitForIdle()
        compose.onNodeWithText("WhatsApp 会话").assertExists()
        compose.onNodeWithText("Alice").assertExists()
        compose.onNodeWithText("my local reply").assertExists()
        compose.onNodeWithText("Alice").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("hello from bridge").assertExists()
        compose.onNodeWithText("my local reply").assertExists()
        compose.onNodeWithText("P2 只读同步：发送、回执上报和媒体下载在后续阶段接入").assertExists()
        compose.runOnIdle {
            repo.reset()
        }
    }
}
