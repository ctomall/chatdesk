package com.ctomall.chatdesk

import android.content.Context
import org.json.JSONArray

/** Local-only composer aids for real Wupp chats: persistent drafts, quick replies, message search. */
object WuppLocalTools {
    private val defaults = listOf(
        "好的，稍后回复你。",
        "收到，谢谢！",
        "我现在不方便，晚点联系你。",
        "位置发我一下，我过去找你。"
    )

    private fun draftPrefs(context: Context) = context.getSharedPreferences("wupp_drafts", Context.MODE_PRIVATE)
    private fun quickPrefs(context: Context) = context.getSharedPreferences("wupp_quick_replies", Context.MODE_PRIVATE)

    fun getDraft(context: Context, chatJid: String): String = draftPrefs(context).getString("draft:$chatJid", "").orEmpty()

    fun setDraft(context: Context, chatJid: String, text: String) {
        val editor = draftPrefs(context).edit()
        if (text.isEmpty()) editor.remove("draft:$chatJid") else editor.putString("draft:$chatJid", text)
        editor.apply()
    }

    fun getQuickReplies(context: Context): List<String> {
        val raw = quickPrefs(context).getString("items", null) ?: return defaults
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() }
        }.getOrNull() ?: defaults
    }

    fun saveQuickReplies(context: Context, replies: List<String>) {
        val arr = JSONArray()
        replies.map { it.trim() }.filter { it.isNotEmpty() }.distinct().forEach { arr.put(it) }
        quickPrefs(context).edit().putString("items", arr.toString()).apply()
    }

    fun resetQuickReplies(context: Context) {
        quickPrefs(context).edit().remove("items").apply()
    }

    fun searchMessages(messages: List<WuppMessage>, data: WuppData, query: String): List<WuppMessage> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return messages
        return messages.filter { m ->
            val sender = when {
                m.fromMe -> data.ownProfile.pushName.ifBlank { "我" }
                else -> m.senderName.ifBlank { data.names[m.senderJid].orEmpty() }.ifBlank { data.contacts[m.senderJid]?.name.orEmpty() }
                    .ifBlank { wuppShortJid(m.senderJid) }
            }
            listOf(m.text, m.caption, m.fileName, sender, m.mimeType, m.msgType).any { it.lowercase().contains(q) }
        }
    }

    fun searchEverything(data: WuppData, query: String, messageLimit: Int = 80): WuppGlobalSearchResult {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return WuppGlobalSearchResult()
        fun hit(text: String) = text.lowercase().contains(q)
        val messageHits = data.messages.flatMap { (jid, list) ->
            list.map { WuppMessageHit(jid, it) }
        }.filter { hitItem ->
            val m = hitItem.message
            hit(m.text) || hit(m.caption) || hit(m.fileName) || hit(m.senderName) || hit(m.msgType) || hit(m.mimeType)
        }.sortedByDescending { it.message.timestamp }.take(messageLimit)
        val chats = data.chats.filter { chat ->
            val name = wuppDisplayName(chat, data)
            hit(name) || hit(chat.jid) || hit(chat.lastMessage) || hit(data.names[chat.jid].orEmpty())
        }.sortedByDescending { it.lastTimestamp }
        val contacts = data.contacts.values.filter { c ->
            hit(c.name) || hit(c.jid) || hit(c.altJid) || hit(c.about)
        }
        val groups = data.groups.values.filter { g -> hit(g.name) || hit(g.jid) || hit(g.description) || hit(g.topic) }
        val channels = data.channels.values.filter { ch -> hit(ch.name) || hit(ch.jid) || hit(ch.description) }
        val statuses = data.statuses.values.filter { s -> hit(s.text) || hit(s.caption) || hit(s.senderName) }.sortedByDescending { it.timestamp }
        return WuppGlobalSearchResult(messageHits, chats, contacts, groups, channels, statuses)
    }
}

data class WuppMessageHit(val chatJid: String, val message: WuppMessage)

data class WuppGlobalSearchResult(
    val messages: List<WuppMessageHit> = emptyList(),
    val chats: List<WuppChat> = emptyList(),
    val contacts: List<WuppContact> = emptyList(),
    val groups: List<WuppGroup> = emptyList(),
    val channels: List<WuppChannel> = emptyList(),
    val statuses: List<WuppStatus> = emptyList()
) {
    val total: Int get() = messages.size + chats.size + contacts.size + groups.size + channels.size + statuses.size
}
