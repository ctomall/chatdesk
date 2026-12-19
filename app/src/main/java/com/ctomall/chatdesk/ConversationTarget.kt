package com.ctomall.chatdesk

/** Explicit destination. Labels, local phone numbers and display names never imply network permission. */
sealed interface ConversationTarget {
    data class Local(val id: String) : ConversationTarget
    data class WhatsApp(val jid: String) : ConversationTarget
}
