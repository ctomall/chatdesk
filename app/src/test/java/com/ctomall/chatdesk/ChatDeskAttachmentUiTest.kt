package com.ctomall.chatdesk

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xhdpi")
class ChatDeskAttachmentUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun attachmentPanelShowsEightLabelledTargetsInFourColumnsAndRoutesEachAction() {
        val actions = listOf(
            "文档" to BridgeAttachAction.File, "相机" to BridgeAttachAction.Camera,
            "相册" to BridgeAttachAction.Gallery, "目录" to BridgeAttachAction.Catalog,
            "快速回复" to BridgeAttachAction.QuickReply, "位置" to BridgeAttachAction.Location,
            "联系人" to BridgeAttachAction.Contact, "投票" to BridgeAttachAction.Poll
        )
        val picked = mutableListOf<BridgeAttachAction>()
        compose.setContent { BridgeAttachmentPanel(recipientName = "Alice 测试", onDismiss = {}, onAction = { picked += it }) }
        compose.waitForIdle()
        compose.onNodeWithText("发送").assertExists()
        compose.onNodeWithText("最近项目").assertExists()
        compose.onNodeWithText("暂无最近项目").assertExists()
        compose.onNodeWithText("图片").assertDoesNotExist()
        compose.onNodeWithText("视频").assertDoesNotExist()
        for ((label, _) in actions) compose.onNodeWithText(label).assertExists().assertHasClickAction()
        val bounds = actions.map { (label, _) -> compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot }
        for (row in bounds.chunked(4)) {
            assertEquals(4, row.size)
            row.zipWithNext().forEach { (left, right) ->
                assertTrue(left.left < right.left)
                assertEquals(left.top, right.top, 1f)
            }
        }
        assertTrue(bounds[4].top > bounds[0].bottom)
        for ((label, expected) in actions) {
            compose.onNodeWithText(label).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
            assertEquals(expected, picked.last())
        }
        assertEquals(actions.map { it.second }, picked)
    }

    @Test fun sendConfirmationNamesRecipientAndOnlyConfirmPathContinues() {
        val pending = ChatDeskPendingAttachment.Contact("张三", "+8613800000000")
        var dismissed = 0
        var confirmed = 0
        compose.setContent {
            BridgeSendConfirmDialog(recipientName = "Alice 测试", pending = pending, onDismiss = { dismissed++ }, onConfirm = { confirmed++ })
        }
        compose.waitForIdle()
        compose.onNodeWithText("确认发送").assertExists()
        compose.onNodeWithText("发送到：Alice 测试（WhatsApp）").assertExists()
        compose.onNodeWithText("名片：张三\n电话：+8613800000000").assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.waitForIdle()
        assertEquals(1, dismissed)
        assertEquals(0, confirmed)
        compose.onNodeWithText("发送").performClick()
        compose.waitForIdle()
        assertEquals(1, confirmed)
    }
}
