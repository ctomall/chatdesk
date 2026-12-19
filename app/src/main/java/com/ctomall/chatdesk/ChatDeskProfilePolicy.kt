package com.ctomall.chatdesk

data class ChatDeskProfileUi(
    val pushNameRequestId: String = "",
    val pushNamePending: Boolean = false,
    val pushNameMessage: String = "",
    val pushNameOk: Boolean? = null,
    val aboutRequestId: String = "",
    val aboutPending: Boolean = false,
    val aboutMessage: String = "",
    val aboutOk: Boolean? = null
)

/** Pure validation/labels for the real WhatsApp profile fields in the local profile sheet. */
object ChatDeskProfilePolicy {
    fun pushNameInput(raw: String): String? {
        val clean = raw.trim()
        return if (clean.isEmpty()) null else clean
    }

    fun pushNameValidationError(raw: String): String? =
        if (raw.trim().isEmpty()) "请输入要显示的 WhatsApp 推送名称" else null

    /** Empty input intentionally maps to clear_text_status; non-blank text sets a permanent About. */
    fun aboutInput(raw: String): String = raw.trim()

    fun aboutActionLabel(raw: String): String =
        if (raw.trim().isEmpty()) "清除 WhatsApp 个性签名" else "更新 WhatsApp 个性签名"

    fun pushNameResultMessage(ok: Boolean, syncPending: Boolean, backendMessage: String): String = backendMessage.ifBlank {
        when {
            !ok -> "WhatsApp 未确认推送名称更新"
            syncPending -> "推送名称已生效，但同步到其他设备尚未完成；稍后可重新提交以重试同步"
            else -> "WhatsApp 推送名称已更新并同步"
        }
    }

    fun aboutResultMessage(ok: Boolean, cleared: Boolean, backendMessage: String): String = backendMessage.ifBlank {
        when {
            !ok -> "WhatsApp 未确认个性签名更新"
            cleared -> "已清除 WhatsApp 个性签名"
            else -> "WhatsApp 个性签名已更新"
        }
    }
}
