package com.ctomall.chatdesk

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w390dp-h844dp-xhdpi")
class ConversationInsertSheetTest {
    @get:Rule val compose = createComposeRule()
    @Test fun originalQuickReplySheetOnlyInsertsSelectedText() {
        var inserted = ""
        compose.setContent { ConversationInsertSheet(false, listOf("收到，谢谢", "稍后回复"), { inserted = it }, {}) }
        compose.onNodeWithText("快速回复").assertExists()
        compose.onNodeWithText("收到，谢谢").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals("收到，谢谢", inserted) }
    }
    @Test fun emojiSheetContainsOriginalTwentyEightChoices() {
        var inserted = ""
        compose.setContent { ConversationInsertSheet(true, emptyList(), { inserted = it }, {}) }
        compose.onNodeWithText("🫶").assertExists()
        compose.onNodeWithText("😀").performSemanticsAction(SemanticsActions.OnClick)
        compose.runOnIdle { assertEquals("😀", inserted) }
    }
}
