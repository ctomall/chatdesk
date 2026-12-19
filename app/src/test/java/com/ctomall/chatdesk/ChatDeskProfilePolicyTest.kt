package com.ctomall.chatdesk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatDeskProfilePolicyTest {
    @Test fun pushNameInputIsTrimmedNonEmptyAndBlankIsRejectedBeforeCallingBridge() {
        assertEquals("小林", ChatDeskProfilePolicy.pushNameInput("  小林  "))
        assertNull(ChatDeskProfilePolicy.pushNameInput("   \n "))
        assertEquals("请输入要显示的 WhatsApp 推送名称", ChatDeskProfilePolicy.pushNameValidationError(""))
        assertNull(ChatDeskProfilePolicy.pushNameValidationError("小林"))
    }

    @Test fun aboutInputBlankMeansClearAndLabelsReflectThatAction() {
        assertEquals("", ChatDeskProfilePolicy.aboutInput("   \n "))
        // Blank input offers clearing; non-blank input offers updating.
        assertEquals("清除 WhatsApp 个性签名", ChatDeskProfilePolicy.aboutActionLabel("   "))
        assertEquals("更新 WhatsApp 个性签名", ChatDeskProfilePolicy.aboutActionLabel("你好"))
        assertEquals("用一句话介绍自己", ChatDeskProfilePolicy.aboutInput("  用一句话介绍自己  "))
    }

    @Test fun resultMessagesDistinguishSyncedPendingFailedAndCleared() {
        assertEquals("WhatsApp 推送名称已更新并同步", ChatDeskProfilePolicy.pushNameResultMessage(true, false, ""))
        assertEquals(
            "推送名称已生效，但同步到其他设备尚未完成；稍后可重新提交以重试同步",
            ChatDeskProfilePolicy.pushNameResultMessage(true, true, "")
        )
        assertEquals("WhatsApp 未确认推送名称更新", ChatDeskProfilePolicy.pushNameResultMessage(false, false, ""))
        assertEquals("后端原因", ChatDeskProfilePolicy.pushNameResultMessage(false, false, "后端原因"))
        assertEquals("WhatsApp 个性签名已更新", ChatDeskProfilePolicy.aboutResultMessage(true, false, ""))
        assertEquals("已清除 WhatsApp 个性签名", ChatDeskProfilePolicy.aboutResultMessage(true, true, ""))
        assertEquals("WhatsApp 未确认个性签名更新", ChatDeskProfilePolicy.aboutResultMessage(false, false, ""))
    }
}
