package com.ctomall.chatdesk

import kotlinx.serialization.Serializable

@Serializable
data class Chat(
    val id: String,
    val kind: String,
    val name: String,
    val avatar: String = "sage",
    val initials: String? = null,
    val icon: String? = null,
    val phone: String? = null,
    val subtitle: String? = null,
    val preview: String = "",
    val time: String = "",
    val unread: Int = 0,
    val risk: Boolean = false,
    val inContacts: Boolean = false,
    val muted: Boolean = false,
    val blocked: Boolean = false,
    val locked: Boolean = false,
    val reported: Boolean = false,
    val online: Boolean = false,
    val favorite: Boolean = false
)

@Serializable
data class Message(
    val id: String,
    val from: String,
    val text: String = "",
    val type: String = "text",
    val time: String = "",
    val status: String? = null,
    val sender: String? = null,
    val riskAction: String? = null,
    val variant: String? = null,
    val title: String? = null,
    val subtitle: String? = null
)

@Serializable
data class CallLog(
    val id: String,
    val chatId: String = "",
    val title: String = "",
    val phone: String = "",
    val dir: String,
    val time: String
)

@Serializable
data class StatusItem(
    val id: String,
    val name: String,
    val avatar: String = "sage",
    val initials: String = "",
    val icon: String? = null,
    val time: String = "",
    val bg: String = "mint",
    val glyph: String = "✦",
    val caption: String = "",
    val seen: Boolean = false
)

@Serializable
data class SettingsData(
    val theme: String = "light",
    val readReceipts: Boolean = false,
    val onlinePresence: Boolean = false,
    val notificationsMessages: Boolean = false,
    val notificationsPreviews: Boolean = false,
    val notificationsGroups: Boolean = false,
    val autoDownload: Boolean = false,
    val greetingEnabled: Boolean = false,
    val greetingText: String = "",
    val awayEnabled: Boolean = false,
    val awayText: String = "",
    val quickReplies: List<String> = emptyList(),
    val favorites: List<String> = emptyList(),
    val promoText: String = ""
)

@Serializable
data class AppData(
    val schemaVersion: Int = 2,
    val chats: List<Chat>,
    val messages: Map<String, List<Message>>,
    val calls: List<CallLog>,
    val statuses: List<StatusItem>,
    val settings: SettingsData = SettingsData()
)

/** No pre-filled contacts, chats, calls or statuses. */
fun emptyData(): AppData = AppData(
    chats = emptyList(),
    messages = emptyMap(),
    calls = emptyList(),
    statuses = emptyList(),
    settings = SettingsData()
)
