package com.ctomall.chatdesk

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class ChatDeskMediaUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun bubbleActionBarOffersOneDownloadThenRetryWithClickableFeedback() {
        var clicks = 0
        val ui = mutableStateOf(BridgeMediaUi(BridgeMediaState.DOWNLOADABLE, actionLabel = "下载", sizeLabel = "200.0 KB"))
        compose.setContent {
            val c = dsColors
            VisualMediaActionBar(c = c, ui = ui.value, textColor = c.text, metaColor = c.text3, onDownload = { clicks++ })
        }
        compose.waitForIdle()
        compose.onNodeWithText("下载").assertExists()
        compose.onNodeWithText("200.0 KB").assertExists()
        compose.onNodeWithText("下载").performClick()
        compose.waitForIdle()
        assertEquals(1, clicks)
        compose.runOnIdle { ui.value = BridgeMediaUi(BridgeMediaState.FAILED, message = "图片下载失败，请重试", actionLabel = "重试") }
        compose.waitForIdle()
        compose.onNodeWithText("图片下载失败，请重试").assertExists()
        compose.onNodeWithText("下载").assertDoesNotExist()
        compose.onNodeWithText("重试").performClick()
        compose.waitForIdle()
        assertEquals(2, clicks)
        compose.runOnIdle { ui.value = BridgeMediaUi(BridgeMediaState.UNAVAILABLE, message = "当前没有下载资料，可请对方重发") }
        compose.waitForIdle()
        compose.onNodeWithText("当前没有下载资料，可请对方重发").assertExists()
        compose.onNodeWithText("重试").assertDoesNotExist()
        compose.onNodeWithText("下载").assertDoesNotExist()
    }
}
