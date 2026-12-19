package com.ctomall.chatdesk

data class ChatDeskChatActionOption(val action: String, val label: String, val icon: String)

/** Real WhatsApp chat-management actions exposed in the conversation options dialog. */
object ChatDeskActionPolicy {
    val ACTIONS = setOf("archive", "unarchive", "pin", "unpin", "mute", "unmute")

    fun options(thread: ChatDeskThread?): List<ChatDeskChatActionOption> = listOf(
        if (thread?.archived == true) ChatDeskChatActionOption("unarchive", "取消归档", "archive")
        else ChatDeskChatActionOption("archive", "归档会话", "archive"),
        if ((thread?.pinned ?: 0) > 0) ChatDeskChatActionOption("unpin", "取消置顶", "pin")
        else ChatDeskChatActionOption("pin", "置顶会话", "pin"),
        if (thread?.muted == true) ChatDeskChatActionOption("unmute", "取消静音", "bell-off")
        else ChatDeskChatActionOption("mute", "静音会话", "bell-off")
    )

    fun successMessage(action: String): String = when (action.lowercase()) {
        "archive" -> "已归档"
        "unarchive" -> "已取消归档"
        "pin" -> "已置顶"
        "unpin" -> "已取消置顶"
        "mute" -> "已静音"
        "unmute" -> "已取消静音"
        else -> "会话状态已更新"
    }
}
